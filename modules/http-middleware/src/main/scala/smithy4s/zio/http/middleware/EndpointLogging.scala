package smithy4s.zio.http.middleware

import smithy4s.zio.http.middleware.internal.{
  ClientMiddleware,
  Observe,
  ServerMiddleware
}
import smithy4s.zio.http.{
  ClientEndpointMiddleware,
  EnvironmentServerEndpointMiddleware
}
import zio.{Cause, Duration, LogAnnotation, LogLevel, UIO, ZIO}

object EndpointLogging {

  val defaultLevel: Outcome => LogLevel = {
    case Outcome.Success(_)            => LogLevel.Info
    case Outcome.DeclaredError(_)      => LogLevel.Warning
    case Outcome.InvalidRequest(_)     => LogLevel.Warning
    case Outcome.ErrorResponse(status) =>
      if (status.isServerError) LogLevel.Error else LogLevel.Warning
    case Outcome.Failure(_) => LogLevel.Error
  }

  def server[R](
      level: Outcome => LogLevel = defaultLevel
  ): EnvironmentServerEndpointMiddleware[R] =
    ServerMiddleware[R] { (info, classify) => run => request =>
      Observe(run(request), classify)(log("served", info, level))
    }

  def client(
      level: Outcome => LogLevel = defaultLevel
  ): ClientEndpointMiddleware =
    ClientMiddleware { info => run => outgoing =>
      Observe(run(outgoing), ClientMiddleware.classify)(
        log("called", info, level)
      )
    }

  private def log(
      verb: String,
      info: EndpointInfo,
      level: Outcome => LogLevel
  )(outcome: Outcome, duration: Duration): UIO[Unit] = {
    val millis = duration.toMillis
    val message = s"${info.name} $verb in $millis ms: ${describe(outcome)}"
    val annotations = Set(
      LogAnnotation("service", info.service.show),
      LogAnnotation("operation", info.operation.name),
      LogAnnotation("outcome", outcome.label),
      LogAnnotation("duration_ms", millis.toString)
    ) ++ status(outcome).map(LogAnnotation("status", _))
    val entry = outcome match {
      case Outcome.Failure(error) => ZIO.logCause(message, Cause.fail(error))
      case _                      => ZIO.log(message)
    }
    ZIO.logLevel(level(outcome))(ZIO.logAnnotate(annotations)(entry))
  }

  private def status(outcome: Outcome): Option[String] =
    outcome match {
      case Outcome.Success(status)       => Some(status.code.toString)
      case Outcome.ErrorResponse(status) => Some(status.code.toString)
      case _                             => None
    }

  private def describe(outcome: Outcome): String =
    outcome match {
      case Outcome.Success(status)       => status.code.toString
      case Outcome.ErrorResponse(status) => status.code.toString
      case Outcome.DeclaredError(error)  =>
        s"declared error ${error.getClass.getSimpleName}"
      case Outcome.InvalidRequest(error) =>
        s"invalid request (${error.getMessage})"
      case Outcome.Failure(error) =>
        s"failed with ${error.getClass.getSimpleName}"
    }
}
