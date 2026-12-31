package smithy4s.zio.http.middleware

import smithy4s.{Hints, ShapeId}

final case class EndpointInfo(
    service: ShapeId,
    operation: ShapeId,
    serviceHints: Hints,
    operationHints: Hints
) {
  def name: String = s"${service.name}.${operation.name}"
}
