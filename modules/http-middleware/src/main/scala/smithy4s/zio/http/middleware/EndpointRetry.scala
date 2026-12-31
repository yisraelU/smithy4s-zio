package smithy4s.zio.http.middleware

import smithy.api.{Idempotent, Readonly}
import smithy4s.zio.http.ClientEndpointMiddleware
import smithy4s.zio.http.middleware.internal.ClientMiddleware
import zio.http.{Response, Status}
import zio.{Schedule, ZIO}

import scala.util.control.NoStackTrace

object EndpointRetry {

  val defaultRetryableStatuses: Set[Status] = Set(
    Status.TooManyRequests,
    Status.BadGateway,
    Status.ServiceUnavailable,
    Status.GatewayTimeout
  )

  def isSafeToRetry(endpoint: EndpointInfo): Boolean =
    endpoint.operationHints.has[Readonly] ||
      endpoint.operationHints.has[Idempotent]

  def client(
      schedule: Schedule[Any, Any, Any],
      retryableStatuses: Set[Status] = defaultRetryableStatuses,
      appliesTo: EndpointInfo => Boolean = isSafeToRetry
  ): ClientEndpointMiddleware =
    ClientMiddleware { info => run =>
      if (!appliesTo(info)) run
      else
        outgoing =>
          run(outgoing)
            .flatMap { response =>
              if (retryableStatuses.contains(response.status))
                ZIO.fail(RetryableResponse(response))
              else ZIO.succeed(response)
            }
            .retry(schedule)
            .catchSome { case RetryableResponse(response) =>
              ZIO.succeed(response)
            }
    }

  private final case class RetryableResponse(response: Response)
      extends RuntimeException
      with NoStackTrace
}
