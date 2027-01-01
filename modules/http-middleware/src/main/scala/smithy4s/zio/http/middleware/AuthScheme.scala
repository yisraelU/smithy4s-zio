package smithy4s.zio.http.middleware

import smithy.api.{
  Auth,
  HttpApiKeyAuth,
  HttpApiKeyLocations,
  HttpBasicAuth,
  HttpBearerAuth,
  OptionalAuth
}
import smithy4s.ShapeId

sealed trait AuthScheme {
  def challenge: String
}

object AuthScheme {
  case object Bearer extends AuthScheme {
    val challenge = "Bearer"
  }
  case object Basic extends AuthScheme {
    val challenge = "Basic"
  }
  final case class ApiKey(
      name: String,
      inHeader: Boolean,
      scheme: Option[String]
  ) extends AuthScheme {
    def challenge: String = scheme.getOrElse(s"ApiKey name=\"$name\"")
  }

  final case class Requirement(schemes: List[AuthScheme], optional: Boolean) {
    def isRequired: Boolean = schemes.nonEmpty && !optional
  }

  def requirement(endpoint: EndpointInfo): Requirement = {
    val declared: List[(ShapeId, AuthScheme)] = List(
      endpoint.serviceHints
        .get[HttpBearerAuth]
        .map(_ => HttpBearerAuth.id -> Bearer),
      endpoint.serviceHints.get[HttpApiKeyAuth].map { trt =>
        HttpApiKeyAuth.id -> ApiKey(
          trt.name.value,
          trt.in == HttpApiKeyLocations.HEADER,
          trt.scheme.map(_.value)
        )
      },
      endpoint.serviceHints
        .get[HttpBasicAuth]
        .map(_ => HttpBasicAuth.id -> Basic)
    ).flatten

    val selected: Option[Set[ShapeId]] =
      endpoint.operationHints
        .get(Auth)
        .orElse(endpoint.serviceHints.get(Auth))
        .map(_.value.map(_.value))

    val schemes = selected match {
      case Some(ids) => declared.collect { case (id, s) if ids(id) => s }
      case None      => declared.map(_._2)
    }
    Requirement(schemes, endpoint.operationHints.has[OptionalAuth])
  }
}
