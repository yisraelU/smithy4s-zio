package smithy4s.zio

import smithy4s.Endpoint
import zio.{Scope, Task, ZIO}
import zio.http.{Client, Request, Response, Routes}

package object http {
  type ResourcefulTask[Output] = ZIO[Scope, Throwable, Output]
  type HttpRoutes = Routes[Any, Throwable]
  type ClientEndpointMiddleware = Endpoint.Middleware[Client]
  type ServerEndpointMiddleware = Endpoint.Middleware[HttpRoutes]
  type SimpleHandler = Request => Task[Response]
}
