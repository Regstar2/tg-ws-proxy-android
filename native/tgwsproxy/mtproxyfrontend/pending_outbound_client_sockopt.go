//go:build linux || android

package mtproxyfrontend

import (
	"context"
	"net"
	"syscall"
	"time"
)

const pendingOutboundClientCheckInterval = 150 * time.Millisecond

// Observe only terminal errors reported by the accepted TCP socket. An
// orderly FIN can be a write-half-close, so it must not cancel pending setup.
// No application bytes are read and no connection deadlines are changed.
func pendingOutboundClientContext(parent context.Context, conn net.Conn) (context.Context, context.CancelCauseFunc, func()) {
	tcp, ok := conn.(*net.TCPConn)
	if !ok {
		return parent, func(error) {}, func() {}
	}
	raw, err := tcp.SyscallConn()
	if err != nil {
		return parent, func(error) {}, func() {}
	}

	ctx, cancel := context.WithCancelCause(parent)
	finished := make(chan struct{})
	exited := make(chan struct{})
	go func() {
		defer close(exited)
		ticker := time.NewTicker(pendingOutboundClientCheckInterval)
		defer ticker.Stop()
		for {
			select {
			case <-finished:
				return
			case <-ctx.Done():
				return
			case <-ticker.C:
				select {
				case <-finished:
					return
				case <-ctx.Done():
					return
				default:
				}
				var socketError int
				var optionErr error
				if err := raw.Control(func(fd uintptr) {
					socketError, optionErr = syscall.GetsockoptInt(int(fd), syscall.SOL_SOCKET, syscall.SO_ERROR)
				}); err != nil || optionErr != nil {
					// Failure to inspect is not evidence that the peer left.
					return
				}
				if socketError != 0 {
					// SO_ERROR clears the saved error. Preserve the observed
					// error as the cancellation cause, not a provider failure.
					cancel(syscall.Errno(socketError))
					return
				}
			}
		}
	}()
	return ctx, cancel, func() {
		close(finished)
		<-exited
	}
}
