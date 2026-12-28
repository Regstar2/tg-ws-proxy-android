package main

import (
	"context"
	"encoding/base64"
	"encoding/binary"
	"errors"
	"io"
	"net"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"

	"tg-ws-proxy/mtproxyfrontend"
)

const customSocks5Prefix = "socks5_"
const customSocks5AttemptTimeout = 4 * time.Second
const maxCustomSocks5Routes = 32

type customSocks5Endpoint struct {
	host       string
	port       int
	authPacket []byte // nil means explicit no-auth; never stringify the payload.
	// Never populated by the runtime token parser; permits local fixture servers only.
	allowLoopbackForTest bool
}

func (e customSocks5Endpoint) String() string   { return "custom_socks5_endpoint" }
func (e customSocks5Endpoint) GoString() string { return e.String() }

func validSocks5AuthPacket(b []byte) bool {
	if len(b) < 5 || len(b) > 513 || b[0] != 1 {
		return false
	}
	u := int(b[1])
	if u == 0 || 2+u >= len(b) {
		return false
	}
	p := int(b[2+u])
	return p > 0 && len(b) == 3+u+p && utf8.Valid(b[2:2+u]) && utf8.Valid(b[3+u:])
}

func isAdbSocksFixture(host string, port int) bool {
	return socks5AdbFixtureBuild && host == "127.0.0.1" && port == 41080
}

func parseCustomSocks5Route(raw string) routeKind {
	if !strings.HasPrefix(raw, customSocks5Prefix) {
		return ""
	}
	id := strings.TrimPrefix(raw, customSocks5Prefix)
	if len(id) != 36 {
		return ""
	}
	for i, c := range id {
		if i == 8 || i == 13 || i == 18 || i == 23 {
			if c != '-' {
				return ""
			}
		} else if !((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')) {
			return ""
		}
	}
	return routeKind(raw)
}

func validSocks5Host(host string) bool {
	if host == "" || len(host) > 253 || strings.EqualFold(strings.TrimSuffix(host, "."), "localhost") {
		return false
	}
	if ip := net.ParseIP(host); ip != nil {
		return !ip.IsUnspecified() && !ip.IsLoopback()
	}
	// A numeric dotted value is an IPv4 address, not a DNS hostname.
	if strings.Trim(host, "0123456789.") == "" {
		return false
	}
	for _, part := range strings.Split(strings.TrimSuffix(host, "."), ".") {
		if len(part) == 0 || len(part) > 63 || part[0] == '-' || part[len(part)-1] == '-' {
			return false
		}
		for _, c := range part {
			if !((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-') {
				return false
			}
		}
	}
	return true
}

// Config may contain an RFC 1929 packet; never log raw tokens, endpoints or packets.
func parseCustomSocks5Endpoints(raw string) (map[routeKind]customSocks5Endpoint, error) {
	out := make(map[routeKind]customSocks5Endpoint)
	if raw == "" {
		return out, nil
	}
	entries := strings.Split(raw, "~")
	if len(entries) > maxCustomSocks5Routes {
		return nil, errors.New("too_many_custom_socks5_routes")
	}
	for _, entry := range entries {
		parts := strings.Split(entry, "|")
		if len(parts) != 3 && len(parts) != 5 {
			return nil, errors.New("invalid_custom_socks5_config")
		}
		route := parseCustomSocks5Route(parts[0])
		decoded, err := base64.RawURLEncoding.DecodeString(parts[1])
		port, portErr := strconv.Atoi(parts[2])
		host := string(decoded)
		if route == "" || err != nil || portErr != nil || port < 1 || port > 65535 || (!validSocks5Host(host) && !isAdbSocksFixture(host, port)) {
			return nil, errors.New("invalid_custom_socks5_config")
		}
		if _, exists := out[route]; exists {
			return nil, errors.New("duplicate_custom_socks5_route")
		}
		ep := customSocks5Endpoint{host: host, port: port}
		if len(parts) == 5 {
			if parts[3] != "auth" || len(parts[4]) > 684 {
				return nil, errors.New("invalid_custom_socks5_credentials")
			}
			packet, err := base64.RawURLEncoding.Strict().DecodeString(parts[4])
			if err != nil || !validSocks5AuthPacket(packet) {
				return nil, errors.New("invalid_custom_socks5_credentials")
			}
			ep.authPacket = packet
		}
		out[route] = ep
	}
	return out, nil
}

func socks5ConnectRequest(host string, port int) ([]byte, error) {
	if port < 1 || port > 65535 {
		return nil, errors.New("socks5_target_invalid")
	}
	msg := []byte{5, 1, 0}
	if ip := net.ParseIP(host); ip != nil {
		if v4 := ip.To4(); v4 != nil {
			msg = append(append(msg, 1), v4...)
		} else {
			msg = append(append(msg, 4), ip.To16()...)
		}
	} else {
		if !validSocks5Host(host) || len(host) > 255 {
			return nil, errors.New("socks5_target_invalid")
		}
		msg = append(append(msg, 3, byte(len(host))), []byte(host)...)
	}
	return binary.BigEndian.AppendUint16(msg, uint16(port)), nil
}

// The whole candidate attempt is bounded, including method selection, CONNECT
// reply and the initial relay write. Closing on cancellation also interrupts I/O.
func openCustomSocks5(ctx context.Context, endpoint customSocks5Endpoint, host string, port int, first []byte) (net.Conn, error) {
	request, err := socks5ConnectRequest(host, port)
	if err != nil {
		return nil, err
	}
	ctx, cancel := context.WithTimeout(ctx, customSocks5AttemptTimeout)
	defer cancel()
	dialer := &net.Dialer{Timeout: customSocks5AttemptTimeout, KeepAlive: 60 * time.Second}
	conn, err := dialer.DialContext(ctx, "tcp", net.JoinHostPort(endpoint.host, strconv.Itoa(endpoint.port)))
	if err != nil {
		return nil, errors.New("socks5_connect_failed")
	}
	// DNS aliases can resolve to the local listener even when the entered
	// hostname passed validation. Close before sending any SOCKS handshake.
	if peer, ok := conn.RemoteAddr().(*net.TCPAddr); ok && !endpoint.allowLoopbackForTest &&
		(peer.IP.IsLoopback() || peer.IP.IsUnspecified()) &&
		!(isAdbSocksFixture(endpoint.host, endpoint.port) && peer.IP.String() == "127.0.0.1" && peer.Port == 41080) {
		_ = conn.Close()
		return nil, errors.New("socks5_endpoint_loopback")
	}
	stop := context.AfterFunc(ctx, func() { _ = conn.Close() })
	ok := false
	defer func() {
		stop()
		if !ok {
			_ = conn.Close()
		}
	}()
	deadline, _ := ctx.Deadline()
	if conn.SetDeadline(deadline) != nil {
		return nil, errors.New("socks5_handshake_failed")
	}
	wanted := byte(0)
	if endpoint.authPacket != nil {
		wanted = 2
	}
	if writeFullConn(conn, []byte{5, 1, wanted}) != nil {
		return nil, errors.New("socks5_handshake_failed")
	}
	var method [2]byte
	if _, err := io.ReadFull(conn, method[:]); err != nil || method[0] != 5 {
		return nil, errors.New("socks5_handshake_failed")
	}
	if method[1] != wanted {
		return nil, errors.New("socks5_auth_unsupported")
	}
	if wanted == 2 {
		if writeFullConn(conn, endpoint.authPacket) != nil {
			return nil, errors.New("socks5_auth_failed")
		}
		var reply [2]byte
		if _, err := io.ReadFull(conn, reply[:]); err != nil || reply[0] != 1 || reply[1] != 0 {
			return nil, errors.New("socks5_auth_failed")
		}
	}
	if writeFullConn(conn, request) != nil {
		return nil, errors.New("socks5_handshake_failed")
	}
	var reply [4]byte
	if _, err := io.ReadFull(conn, reply[:]); err != nil || reply[0] != 5 || reply[2] != 0 {
		return nil, errors.New("socks5_handshake_failed")
	}
	if reply[1] != 0 {
		return nil, errors.New("socks5_target_rejected")
	}
	n := 0
	switch reply[3] {
	case 1:
		n = 4
	case 4:
		n = 16
	case 3:
		var length [1]byte
		if _, err := io.ReadFull(conn, length[:]); err != nil || length[0] == 0 {
			return nil, errors.New("socks5_handshake_failed")
		}
		n = int(length[0])
	default:
		return nil, errors.New("socks5_handshake_failed")
	}
	if _, err := io.ReadFull(conn, make([]byte, n+2)); err != nil {
		return nil, errors.New("socks5_handshake_failed")
	}
	if writeFullConn(conn, first) != nil {
		return nil, errors.New("socks5_init_failed")
	}
	if !stop() || ctx.Err() != nil || conn.SetDeadline(time.Time{}) != nil {
		return nil, errors.New("socks5_connect_cancelled")
	}
	ok = true
	return conn, nil
}

type mtProtoCustomSocks5Connector struct {
	route         routeKind
	endpoint      customSocks5Endpoint
	resolveTarget mtProtoTargetResolver
}

func (c *mtProtoCustomSocks5Connector) Capability() mtproxyfrontend.OutboundCapability {
	return mtproxyfrontend.OutboundCapability{
		Status: mtProtoRouteDirectReady, SelectedBackend: string(c.route),
	}
}

func (c *mtProtoCustomSocks5Connector) Connect(ctx context.Context, request mtproxyfrontend.OutboundRequest) (net.Conn, mtproxyfrontend.OutboundResult) {
	result := mtproxyfrontend.OutboundResult{SelectedBackend: string(c.route)}
	host, port, ok := c.resolveTarget(request.DCID)
	if request.IsTestDC {
		host, port, ok = mtProtoTestTargetForDC(request.DCID)
	}
	if !ok {
		result.Reason = "dc_target_unavailable"
		result.Err = errors.New(result.Reason)
		return nil, result
	}
	logMtProtoRouteAttempt(ctx, request, c.route, "")
	conn, err := openCustomSocks5(ctx, c.endpoint, host, port, request.RelayInit)
	if err != nil {
		result.Err = err
		result.Reason = err.Error()
		return nil, result
	}
	result.ActualBackend = string(c.route)
	result.Reason = "connected"
	return conn, result
}
