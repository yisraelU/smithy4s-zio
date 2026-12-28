package smithy4s.zio.http.internal

import smithy4s.Transformation
import smithy4s.zio.http.{ClientError, ClientIO}
import zio.{RIO, Task, ZIO}

/** Moves the errors an operation declares in and out of the error channel. */
private[http] object ErrorChannels {

  def absorb[R]: Transformation.AbsorbError[ZIO[R, *, *], RIO[R, *]] =
    new Transformation.AbsorbError[ZIO[R, *, *], RIO[R, *]] {
      def apply[E, A](
          fa: ZIO[R, E, A],
          injectError: E => Throwable
      ): RIO[R, A] = fa.mapError(injectError)
    }

  val surface: Transformation.SurfaceError[Task, ClientIO] =
    new Transformation.SurfaceError[Task, ClientIO] {
      def apply[E, A](
          fa: Task[A],
          projectError: Throwable => Option[E]
      ): ClientIO[E, A] =
        fa.mapError { throwable =>
          projectError(throwable) match {
            case Some(error) => ClientError.Modelled(error)
            case None        => ClientError.Unmodelled(throwable)
          }
        }
    }
}
