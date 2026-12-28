package smithy4s.zio

import smithy4s.Endpoint
import zio.IO
import zio.http.{Client, Handler, Request, Response, Routes}

package object http {
  type HttpRoutes = Routes[Any, Throwable]
  type ClientEndpointMiddleware = Endpoint.Middleware[Client]
  type ServerHandler = Handler[Any, Throwable, Request, Response]
  type ServerEndpointMiddleware = Endpoint.Middleware[ServerHandler]

  /** A handler that needs an environment `R` to answer a request. */
  type EnvironmentServerHandler[-R] =
    Handler[R, Throwable, Request, Response]

  /** Middleware for endpoints whose handlers need an environment `R`. */
  type EnvironmentServerEndpointMiddleware[R] =
    Endpoint.Middleware[EnvironmentServerHandler[R]]

  /**
   * The effect of a client call whose error channel separates the errors
   * the operation declares from every other failure.
   */
  type ClientIO[+E, +A] = IO[ClientError[E], A]
}
