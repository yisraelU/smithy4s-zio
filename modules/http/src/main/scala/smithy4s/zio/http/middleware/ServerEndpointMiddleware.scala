package smithy4s.zio.http.middleware

import smithy4s.zio.http.internal.{EffectOps, runRoutes}
import smithy4s.zio.http.{HttpRoutes, ServerEndpointMiddleware, SimpleHandler}
import smithy4s.{Endpoint, Service}
import zio.http.{Handler, Path, Request, Route, RoutePattern, Routes}
import zio.{Task, ZIO}

object ServerEndpointMiddleware {

  trait Simple[F[_]] extends Endpoint.Middleware.Simple[HttpRoutes]

  /**
   * Creates middleware that maps errors using a synchronous function.
   *
   * Note: Smithy4s endpoint errors (typed errors from the service definition)
   * are preserved and not transformed, as they are part of the service contract.
   *
   * @param f partial function to transform non-endpoint errors
   * @return middleware that applies the error transformation
   */
  def mapErrors(
      f: PartialFunction[Throwable, Throwable]
  ): ServerEndpointMiddleware = flatMapErrors(f.andThen(_.pure))

  /**
   * Creates middleware that maps errors using an effectful function.
   *
   * This allows error transformation logic that may itself perform effects.
   * Smithy4s endpoint errors are preserved as they represent the service's
   * error contract.
   *
   * @param f partial function to transform non-endpoint errors (may be effectful)
   * @return middleware that applies the error transformation
   */
  def flatMapErrors(
      f: PartialFunction[Throwable, Task[Throwable]]
  ): ServerEndpointMiddleware =
    new ServerEndpointMiddleware {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): HttpRoutes => HttpRoutes = routes => {
        val run = runRoutes(routes)
        singleRoute { request =>
          run(request).catchAll {
            // Endpoint errors are part of the service contract: they stay as
            // they are so that the protocol encodes them.
            case e @ endpoint.Error(_, _)      => ZIO.fail(e)
            case other if f.isDefinedAt(other) => f(other).flatMap(ZIO.fail(_))
            case other                         => ZIO.fail(other)
          }
        }
      }
    }

  /**
   * Creates middleware that observes errors without transforming them.
   *
   * This allows running side effects (like logging) when errors occur,
   * while preserving the original error for protocol encoding.
   *
   * @param f partial function to run effects on errors
   * @return middleware that observes errors
   */
  def tapErrors(
      f: PartialFunction[Throwable, Task[Unit]]
  ): ServerEndpointMiddleware =
    new ServerEndpointMiddleware {
      def prepare[Alg[_[_, _, _, _, _]]](service: Service[Alg])(
          endpoint: Endpoint[service.Operation, ?, ?, ?, ?, ?]
      ): HttpRoutes => HttpRoutes = routes => {
        val run = runRoutes(routes)
        singleRoute { request =>
          run(request).tapError {
            case e if f.isDefinedAt(e) => f(e).ignore
            case _                     => ZIO.unit
          }
        }
      }
    }

  private def singleRoute(handle: SimpleHandler): HttpRoutes =
    Routes(
      Route.route(RoutePattern.any)(
        Handler.fromFunctionZIO[(Path, Request)](in => handle(in._2))
      )
    )

}
