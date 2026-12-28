package smithy4s.zio.http

import smithy4s.example.*
import smithy4s.example.LibraryServiceOperation.GetBookError
import smithy4s.zio.http.middleware.ServerEndpointMiddleware
import zio.http.*
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{RIO, Ref, Scope, ZEnvironment, ZIO}

/**
 * Routes whose service implementation and middleware read from the ZIO
 * environment.
 */
object EnvironmentRoutesSpec extends ZIOSpecDefault {

  final case class Caller(name: String)

  private val impl: LibraryService[RIO[Caller, *]] =
    new LibraryService[RIO[Caller, *]] {
      def getBook(id: String): RIO[Caller, Book] =
        ZIO.fail(new IllegalStateException("no books"))

      def whoAmI(): RIO[Caller, WhoAmIOutput] =
        ZIO.serviceWith[Caller](caller => WhoAmIOutput(caller.name))
    }

  private val errorAwareImpl: LibraryService.ErrorAware[ZIO[Caller, *, *]] =
    new LibraryService.ErrorAware[ZIO[Caller, *, *]] {
      def getBook(id: String): ZIO[Caller, GetBookError, Book] =
        ZIO.serviceWithZIO[Caller] { caller =>
          ZIO.fail(GetBookError.BookNotFoundCase(BookNotFound(caller.name)))
        }

      def whoAmI(): ZIO[Caller, Nothing, WhoAmIOutput] =
        ZIO.serviceWith[Caller](caller => WhoAmIOutput(caller.name))
    }

  private val addsHeader: ServerEndpointMiddleware =
    new ServerEndpointMiddleware.Simple {
      def prepareWithHints(
          serviceHints: smithy4s.Hints,
          endpointHints: smithy4s.Hints
      ): ServerHandler => ServerHandler =
        _.map(_.addHeader("x-middleware", "applied"))
    }

  private def get(path: String): Request =
    Request.get(URL(Path.decode(path)))

  private def run(
      routes: Routes[Caller, Response],
      request: Request,
      caller: Caller
  ): ZIO[Any, Nothing, Response] =
    ZIO
      .scoped[Caller](routes.runZIO(request))
      .provideEnvironment(ZEnvironment(caller))

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("routes with an environment")(
      test("the implementation reads the environment of the routes") {
        for {
          routes <- SimpleRestJsonBuilder.routes(impl).liftApp
          alice <- run(routes, get("/whoami"), Caller("alice"))
          bob <- run(routes, get("/whoami"), Caller("bob"))
          aliceBody <- alice.body.asString
          bobBody <- bob.body.asString
        } yield assertTrue(
          aliceBody == """{"name":"alice"}""",
          bobBody == """{"name":"bob"}"""
        )
      },
      test("error mapping reads the environment") {
        for {
          routes <- SimpleRestJsonBuilder
            .routes(impl)
            .flatMapErrors { case _: IllegalStateException =>
              ZIO.serviceWith[Caller](caller => BookNotFound(caller.name))
            }
            .liftApp
          response <- run(routes, get("/books/1"), Caller("alice"))
          body <- response.body.asString
        } yield assertTrue(
          response.status == Status.NotFound,
          body == """{"id":"alice"}"""
        )
      },
      test("onError reads the environment") {
        for {
          seen <- Ref.make(List.empty[String])
          routes <- SimpleRestJsonBuilder
            .routes(impl)
            .onError { case error =>
              ZIO.serviceWithZIO[Caller] { caller =>
                seen.update(s"${caller.name}: ${error.getMessage}" :: _)
              }
            }
            .liftApp
          response <- run(routes, get("/books/1"), Caller("alice"))
          messages <- seen.get
        } yield assertTrue(
          response.status == Status.InternalServerError,
          messages == List("alice: no books")
        )
      },
      test("error-tapping middleware reads the environment") {
        for {
          seen <- Ref.make(List.empty[String])
          routes <- SimpleRestJsonBuilder
            .routes(impl)
            .middleware(
              ServerEndpointMiddleware.tapErrors[Caller] { case error =>
                ZIO.serviceWithZIO[Caller] { caller =>
                  seen.update(s"${caller.name}: ${error.getMessage}" :: _)
                }
              }
            )
            .liftApp
          _ <- run(routes, get("/books/1"), Caller("bob"))
          messages <- seen.get
        } yield assertTrue(messages == List("bob: no books"))
      },
      test("middleware written without an environment can be widened") {
        for {
          routes <- SimpleRestJsonBuilder
            .routes(impl)
            .middleware(ServerEndpointMiddleware.widen[Caller](addsHeader))
            .liftApp
          response <- run(routes, get("/whoami"), Caller("alice"))
          body <- response.body.asString
        } yield assertTrue(
          response.rawHeader("x-middleware").contains("applied"),
          body == """{"name":"alice"}"""
        )
      },
      test("an error-aware implementation reads the environment") {
        for {
          routes <- SimpleRestJsonBuilder
            .errorAwareRoutes(errorAwareImpl)
            .liftApp
          response <- run(routes, get("/books/1"), Caller("alice"))
          body <- response.body.asString
        } yield assertTrue(
          response.status == Status.NotFound,
          body == """{"id":"alice"}"""
        )
      },
      test("a zio-http aspect supplies the environment per request") {
        val callerFromHeader: HandlerAspect[Any, Caller] =
          HandlerAspect.interceptIncomingHandler(
            Handler.fromFunction[Request] { request =>
              (request, Caller(request.rawHeader("x-caller").getOrElse("")))
            }
          )
        for {
          routes <- SimpleRestJsonBuilder.routes(impl).liftApp
          served = routes @@ callerFromHeader
          response <- ZIO.scoped[Any](
            served.runZIO(get("/whoami").addHeader("x-caller", "carol"))
          )
          body <- response.body.asString
        } yield assertTrue(body == """{"name":"carol"}""")
      }
    )
}
