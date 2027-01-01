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
import zio.metrics.{Metric, MetricKeyType, MetricLabel}
import zio.{Chunk, Duration, UIO, ZIO}

object EndpointMetrics {

  val defaultBoundaries: Chunk[Double] =
    Chunk(0.005, 0.01, 0.025, 0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10)

  def server[R](
      prefix: String = "smithy4s_server",
      boundaries: Chunk[Double] = defaultBoundaries
  ): EnvironmentServerEndpointMiddleware[R] =
    ServerMiddleware[R] { (info, classify) =>
      val metrics = new Recorder(prefix, boundaries, info)
      run => request => metrics.track(run(request), classify)
    }

  def client(
      prefix: String = "smithy4s_client",
      boundaries: Chunk[Double] = defaultBoundaries
  ): ClientEndpointMiddleware =
    ClientMiddleware { info =>
      val metrics = new Recorder(prefix, boundaries, info)
      run => outgoing => metrics.track(run(outgoing), ClientMiddleware.classify)
    }

  private final class Recorder(
      prefix: String,
      boundaries: Chunk[Double],
      info: EndpointInfo
  ) {
    private val labels = Set(
      MetricLabel("service", info.service.show),
      MetricLabel("operation", info.operation.name)
    )
    private val requests =
      Metric.counter(s"${prefix}_requests_total").tagged(labels)
    private val inFlight =
      Metric.gauge(s"${prefix}_requests_in_flight").tagged(labels)
    private val duration =
      Metric
        .histogram(
          s"${prefix}_request_duration_seconds",
          MetricKeyType.Histogram.Boundaries.fromChunk(boundaries)
        )
        .tagged(labels)

    def track[R](
        effect: ZIO[R, Throwable, zio.http.Response],
        classify: Throwable => Outcome
    ): ZIO[R, Throwable, zio.http.Response] =
      ZIO.acquireReleaseWith(inFlight.increment)(_ => inFlight.decrement) { _ =>
        Observe(effect, classify)(record)
      }

    private def record(outcome: Outcome, elapsed: Duration): UIO[Unit] =
      requests.tagged("outcome", outcome.label).increment *>
        duration.update(elapsed.toNanos / 1e9)
  }
}
