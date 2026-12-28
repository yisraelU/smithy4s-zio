package smithy4s.zio.http

/**
 * Why a client call failed.
 *
 * `E` is the error type the operation declares in its Smithy model.
 */
sealed trait ClientError[+E] extends Product with Serializable

object ClientError {

  /** The service answered with an error the operation declares. */
  final case class Modelled[+E](error: E) extends ClientError[E]

  /**
   * The call failed in a way the operation does not declare: the request
   * could not be sent, the response could not be decoded, or the service
   * answered with an error that is not part of the operation.
   */
  final case class Unmodelled(cause: Throwable) extends ClientError[Nothing]
}
