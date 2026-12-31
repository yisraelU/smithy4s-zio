package smithy4s.zio.http.middleware.internal

import smithy4s.zio.http.middleware.Outcome
import zio.http.Response
import zio.{Clock, Duration, Exit, UIO, ZIO}

private[middleware] object Observe {

  def apply[R](
      effect: ZIO[R, Throwable, Response],
      classify: Throwable => Outcome
  )(
      record: (Outcome, Duration) => UIO[Unit]
  ): ZIO[R, Throwable, Response] =
    Clock.nanoTime.flatMap { start =>
      effect.onExit { exit =>
        Clock.nanoTime.flatMap { end =>
          record(outcome(exit, classify), Duration.fromNanos(end - start))
        }
      }
    }

  private def outcome(
      exit: Exit[Throwable, Response],
      classify: Throwable => Outcome
  ): Outcome =
    exit match {
      case Exit.Success(response) if response.status.isError =>
        Outcome.ErrorResponse(response.status)
      case Exit.Success(response) => Outcome.Success(response.status)
      case Exit.Failure(cause)    =>
        cause.failureOption match {
          case Some(error) => classify(error)
          case None        => Outcome.Failure(cause.squash)
        }
    }
}
