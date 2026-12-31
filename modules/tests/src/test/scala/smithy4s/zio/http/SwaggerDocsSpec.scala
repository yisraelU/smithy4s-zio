package smithy4s.zio.http

import example.hello.HelloWorldService
import example.todo.TodoService
import smithy4s.zio.http.swagger.docs
import zio.Scope
import zio.http.{Header, MediaType, Request, Response, Routes, Status, URL}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}

object SwaggerDocsSpec extends ZIOSpecDefault {

  private def get(routes: Routes[Any, Response], path: String) =
    routes.runZIO(Request.get(URL.decode(path).toOption.get))

  private val routes = docs(HelloWorldService, TodoService)

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("swagger docs")(
      test("the docs path redirects to the index page") {
        for {
          bare <- get(routes, "/docs")
          slash <- get(routes, "/docs/")
        } yield assertTrue(
          bare.status.isRedirection,
          bare.header(Header.Location).map(_.url.path.encode)
            == Some("/docs/index.html"),
          slash.status.isRedirection
        )
      },
      test("the index page and its assets come from swagger-ui") {
        for {
          index <- get(routes, "/docs/index.html")
          html <- index.body.asString
          bundle <- get(routes, "/docs/swagger-ui-bundle.js")
        } yield assertTrue(
          index.status == Status.Ok,
          index.header(Header.ContentType).map(_.mediaType)
            == Some(MediaType.text.html),
          html.contains("swagger-ui"),
          bundle.status == Status.Ok
        )
      },
      test("the initializer lists every service") {
        for {
          response <- get(routes, "/docs/swagger-initializer.js")
          javascript <- response.body.asString
        } yield assertTrue(
          response.status == Status.Ok,
          javascript.contains("./specs/example.hello.HelloWorldService.json"),
          javascript.contains("./specs/example.todo.TodoService.json")
        )
      },
      test("the OpenAPI spec of a listed service is served") {
        for {
          response <- get(
            routes,
            "/docs/specs/example.hello.HelloWorldService.json"
          )
          json <- response.body.asString
        } yield assertTrue(
          response.status == Status.Ok,
          json.contains("\"openapi\""),
          json.contains("HelloWorldService")
        )
      },
      test("a spec that was not listed is not served") {
        for {
          response <- get(
            docs(HelloWorldService),
            "/docs/specs/example.todo.TodoService.json"
          )
        } yield assertTrue(response.status == Status.NotFound)
      },
      test("an unknown asset is not found") {
        for {
          missing <- get(routes, "/docs/no-such-file.js")
          escape <- get(routes, "/docs/..%2F..%2Fpom.properties")
        } yield assertTrue(
          missing.status == Status.NotFound,
          escape.status == Status.NotFound
        )
      },
      test("the docs can be mounted at another path") {
        val moved = docs.withPath("internal/api-docs")(HelloWorldService)
        for {
          redirect <- get(moved, "/internal/api-docs")
          index <- get(moved, "/internal/api-docs/index.html")
          old <- get(moved, "/docs/index.html")
        } yield assertTrue(
          redirect.header(Header.Location).map(_.url.path.encode)
            == Some("/internal/api-docs/index.html"),
          index.status == Status.Ok,
          old.status == Status.NotFound
        )
      }
    )
}
