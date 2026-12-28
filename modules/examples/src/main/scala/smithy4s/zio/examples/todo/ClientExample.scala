package smithy4s.zio.examples.todo

import example.todo.{Order, Title, TodoDescription, TodoServiceGen}
import smithy4s.zio.http.SimpleRestJsonBuilder
import zio.http.{Client, URL}
import zio.{Scope, ZIO, ZIOAppArgs, ZIOAppDefault}
object ClientExample extends ZIOAppDefault {

  private val client = {
    for {
      url <- ZIO.fromEither(URL.decode("http://localhost:8091"))
      httpClient <- ZIO.service[Client]
      clientService <- SimpleRestJsonBuilder(TodoServiceGen)
        .client(httpClient)
        .url(url)
        .lift
    } yield clientService
  }

  private val program: ZIO[Client, Throwable, Unit] =
    for {
      client <- client
      _ <- client.healthCheck().debug
      todo <- client
        .createTodo(
          title = Title("My todo"),
          order = Some(Order(1)),
          description = Some(TodoDescription("My description"))
        )
        .debug
      _ <- client
        .getTodo(
          id = todo.id
        )
        .debug
      _ <- client
        .updateTodo(
          id = todo.id,
          title = Some(Title("My todo")),
          order = Some(Order(1)),
          description = Some(TodoDescription("My description")),
          completed = Some(true)
        )
        .debug
      _ <- client
        .deleteTodo(
          id = todo.id
        )
        .debug
      _ <- client.deleteAll().debug
    } yield ()

  override def run: ZIO[Any & ZIOAppArgs & Scope, Any, Any] =
    program.provide(Client.default)
}
