//go:build !linux && !android

package mtproxyfrontend

import (
	"context"
	"net"
)

func pendingOutboundClientContext(parent context.Context, _ net.Conn) (context.Context, context.CancelCauseFunc, func()) {
	return parent, func(error) {}, func() {}
}
