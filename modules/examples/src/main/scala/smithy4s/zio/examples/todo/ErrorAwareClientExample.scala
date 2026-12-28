package smithy4s.zio.examples.todo

import example.todo.TodoServiceOperation.GetTodoError
import example.todo.{Id, Order, Title, TodoServiceGen}
import smithy4s.zio.http.{ClientError, SimpleRestJsonBuilder}
import zio.http.{Client, URL}
import zio.{Console, Scope, ZIO, ZIOAppArgs, ZIOAppDefault}

/**
 * Calls the todo service with a client whose errors tell what the service
 * declares apart from every other failure.
 */
object ErrorAwareClientExample extends ZIOAppDefault {

  private val client =
    for {
      url <- ZIO.fromEither(URL.decode("http://localhost:8091"))
      httpClient <- ZIO.service[Client]
      todos <- SimpleRestJsonBuilder(TodoServiceGen)
        .client(httpClient)
        .url(url)
        .liftErrorAware
    } yield todos

  private val program: ZIO[Client, Throwable, Unit] =
    for {
      todos <- client
      created <- todos
        .createTodo(title = Title("My todo"), order = Some(Order(1)))
        .mapError(failure)
      _ <- Console.printLine(s"Created ${created.id}")
      _ <- todos
        .getTodo(Id("no-such-id"))
        .foldZIO(
          {
            case ClientError.Modelled(GetTodoError.TodoNotFoundCase(e)) =>
              Console.printLine(s"As declared by the service: ${e.message}")
            case ClientError.Unmodelled(cause) =>
              ZIO.fail(cause)
          },
          todo => Console.printLine(s"Unexpectedly found $todo")
        )
    } yield ()

  // createTodo declares no errors, so the only way it fails is Unmodelled
  private def failure(error: ClientError[Nothing]): Throwable =
    error match {
      case ClientError.Unmodelled(cause) => cause
      case ClientError.Modelled(nothing) => nothing
    }

  override def run: ZIO[Any & ZIOAppArgs & Scope, Any, Any] =
    program.provide(Client.default)
}
