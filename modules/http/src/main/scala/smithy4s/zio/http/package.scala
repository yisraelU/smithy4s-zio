package smithy4s.zio

import smithy4s.Endpoint
import zio.{Scope, ZIO}
import zio.http.{Client, Handler, Request, Response, Routes}

package object http {
  type ResourcefulTask[Output] = ZIO[Scope, Throwable, Output]
  type HttpRoutes = Routes[Any, Throwable]
  type ClientEndpointMiddleware = Endpoint.Middleware[Client]
  type ServerHandler = Handler[Any, Throwable, Request, Response]
  type ServerEndpointMiddleware = Endpoint.Middleware[ServerHandler]
}
