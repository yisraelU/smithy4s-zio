package smithy4s.zio.http

import zio.http.{Request, Response, Status}
import zio.{Cause, FiberRef, Task, Unsafe, ZIO}

object TestRoutes {

  private val capturedFailure: FiberRef[Option[Cause[Throwable]]] =
    Unsafe.unsafe { implicit unsafe =>
      FiberRef.unsafe.make[Option[Cause[Throwable]]](None)
    }

  /**
   * Runs the routes against a request and fails with the error the routes
   * failed with.
   *
   * Routes answer every failure with a Response, so the failure is recorded
   * on its way out of the routes and re-raised, which lets a test assert on
   * the error itself.
   */
  def runRoutes(routes: HttpRoutes): Request => Task[Response] = {
    val recording = routes.handleErrorCauseZIO { cause =>
      capturedFailure
        .set(Some(cause))
        .as(Response.status(Status.InternalServerError))
    }
    (request: Request) =>
      capturedFailure.locally(None) {
        ZIO.scoped(recording.runZIO(request)).flatMap { response =>
          capturedFailure.get.flatMap {
            case Some(cause) => ZIO.failCause(cause)
            case None        => ZIO.succeed(response)
          }
        }
      }
  }
}
