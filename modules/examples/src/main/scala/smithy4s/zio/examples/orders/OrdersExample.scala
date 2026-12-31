package smithy4s.zio.examples.orders

import example.orders.*
import smithy4s.zio.http.SimpleRestJsonBuilder
import smithy4s.zio.http.middleware.*
import zio.http.{Client, Server, URL}
import zio.{Ref, Schedule, Task, ZIO, ZIOAppDefault, durationInt}

final case class User(name: String)

object Users {
  val current: EndpointAuth.Principal[User] = EndpointAuth.principal[User]

  def authenticate(credentials: Credentials): Task[User] =
    credentials match {
      case Credentials.Bearer("sam-token") => ZIO.succeed(User("sam"))
      case _ => ZIO.fail(NotSignedIn("The token is not valid"))
    }
}

final class Orders(orders: Ref[Map[String, Order]]) extends OrderService[Task] {

  def getOrder(id: String): Task[Order] =
    orders.get.flatMap { all =>
      ZIO.fromOption(all.get(id)).orElseFail(OrderNotFound(id))
    }

  def placeOrder(item: String, quantity: Int): Task[Order] =
    for {
      user <- Users.current.get.someOrFail(NotSignedIn("Sign in first"))
      id <- orders.get.map(all => (all.size + 1).toString)
      order = Order(id, item, quantity, user.name)
      _ <- orders.update(_ + (id -> order))
    } yield order

  def cancelOrder(id: String): Task[Unit] =
    orders.modify { all =>
      if (all.contains(id)) (ZIO.unit, all - id)
      else (ZIO.fail(OrderNotFound(id)), all)
    }.flatten

  def health(): Task[HealthOutput] = ZIO.succeed(HealthOutput("ok"))
}

object OrdersServer extends ZIOAppDefault {

  val middleware =
    Users.current
      .server[Any](Users.authenticate, NotSignedIn("Sign in first"))
      .andThen(EndpointTimeout.server(2.seconds))
      .andThen(EndpointMetrics.server())
      .andThen(EndpointLogging.server())

  override def run =
    for {
      orders <- Ref.make(Map.empty[String, Order])
      _ <- SimpleRestJsonBuilder
        .routes(new Orders(orders))
        .middleware(middleware)
        .mapErrors { case timeout: EndpointTimeout.TimedOut =>
          Overloaded(timeout.getMessage)
        }
        .serve
        .provide(Server.defaultWithPort(8092))
    } yield ()
}

object OrdersClient extends ZIOAppDefault {

  val middleware =
    EndpointAuth
      .client(Credentials.Bearer("sam-token"))
      .andThen(
        EndpointRetry.client(
          Schedule.exponential(100.millis) && Schedule.recurs(3)
        )
      )
      .andThen(EndpointTimeout.client(5.seconds))
      .andThen(EndpointLogging.client())

  override def run =
    (for {
      http <- ZIO.service[Client]
      url <- ZIO.fromEither(URL.decode("http://localhost:8092"))
      orders <- SimpleRestJsonBuilder(OrderService)
        .client(http)
        .url(url)
        .middleware(middleware)
        .lift
      health <- orders.health()
      placed <- orders.placeOrder("espresso", 2)
      found <- orders.getOrder(placed.id)
      _ <- orders.cancelOrder(placed.id)
      _ <- zio.Console.printLine(s"${health.status}: $found")
    } yield ()).provide(Client.default)
}
