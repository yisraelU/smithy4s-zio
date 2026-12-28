package smithy4s.zio.http

import smithy4s.example.*
import smithy4s.example.LibraryServiceOperation.GetBookError
import zio.http.{Client, Server, URL}
import zio.test.{Spec, TestEnvironment, ZIOSpecDefault, assertTrue}
import zio.{Exit, IO, Scope, ZIO}

/**
 * A server and a client whose operations carry the errors they declare in
 * the error channel, talking over a real socket.
 */
object ErrorAwareSpec extends ZIOSpecDefault {

  private val impl: LibraryService.ErrorAware[IO] =
    new LibraryService.ErrorAware[IO] {
      def getBook(id: String): IO[GetBookError, Book] = id match {
        case "missing" =>
          ZIO.fail(GetBookError.BookNotFoundCase(BookNotFound(id)))
        case "taken" =>
          ZIO.fail(GetBookError.BookCheckedOutCase(BookCheckedOut(id)))
        case "broken" => ZIO.die(new IllegalStateException("boom"))
        case _        => ZIO.succeed(Book(s"Book $id"))
      }

      def whoAmI(): IO[Nothing, WhoAmIOutput] =
        ZIO.succeed(WhoAmIOutput("anonymous"))
    }

  private def clientFor(
      url: URL
  ): ZIO[Client, Throwable, LibraryService.ErrorAware[ClientIO]] =
    ZIO.serviceWithZIO[Client] { httpClient =>
      SimpleRestJsonBuilder(LibraryService)
        .client(httpClient)
        .url(url)
        .liftErrorAware
    }

  private val client
      : ZIO[Server & Client, Throwable, LibraryService.ErrorAware[ClientIO]] =
    for {
      routes <- SimpleRestJsonBuilder.errorAwareRoutes(impl).liftApp
      _ <- ZIO.serviceWithZIO[Server](_.install(routes))
      port <- ZIO.serviceWithZIO[Server](_.port)
      url <- ZIO.fromEither(URL.decode(s"http://localhost:$port"))
      client <- clientFor(url)
    } yield client

  override def spec: Spec[TestEnvironment & Scope, Any] =
    suite("error-aware server and client")(
      test("a successful call returns the output") {
        for {
          client <- client
          book <- client.getBook("42")
        } yield assertTrue(book == Book("Book 42"))
      },
      test("each declared error reaches the client as that error") {
        for {
          client <- client
          missing <- client.getBook("missing").exit
          taken <- client.getBook("taken").exit
        } yield assertTrue(
          missing == Exit.fail(
            ClientError.Modelled(
              GetBookError.BookNotFoundCase(BookNotFound("missing"))
            )
          ),
          taken == Exit.fail(
            ClientError.Modelled(
              GetBookError.BookCheckedOutCase(BookCheckedOut("taken"))
            )
          )
        )
      },
      test("a defect in the service is not a declared error") {
        for {
          client <- client
          error <- client.getBook("broken").flip
        } yield assertTrue(error match {
          case ClientError.Unmodelled(_) => true
          case ClientError.Modelled(_)   => false
        })
      },
      test("a call to an operation without errors can still fail") {
        for {
          // nothing listens on this port
          url <- ZIO.fromEither(URL.decode("http://localhost:1"))
          client <- clientFor(url)
          error <- client.whoAmI().flip
        } yield assertTrue(error match {
          case ClientError.Unmodelled(_) => true
          case ClientError.Modelled(_)   => false
        })
      }
    ).provide(Server.defaultWith(_.onAnyOpenPort), Client.default)
}
