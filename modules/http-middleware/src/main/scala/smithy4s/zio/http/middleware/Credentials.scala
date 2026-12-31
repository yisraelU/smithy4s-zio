package smithy4s.zio.http.middleware

sealed trait Credentials

object Credentials {
  final case class Bearer(token: String) extends Credentials {
    override def toString: String = "Bearer(<redacted>)"
  }
  final case class Basic(username: String, password: String)
      extends Credentials {
    override def toString: String = s"Basic($username, <redacted>)"
  }
  final case class ApiKey(key: String) extends Credentials {
    override def toString: String = "ApiKey(<redacted>)"
  }
}
