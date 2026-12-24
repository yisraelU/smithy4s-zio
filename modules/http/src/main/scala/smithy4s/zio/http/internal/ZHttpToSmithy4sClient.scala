package smithy4s.zio.http.internal

import smithy4s.client.UnaryLowLevelClient
import zio.http.{Client, Request, Response}
import zio.{Task, ZIO}

private[http] object ZHttpToSmithy4sClient {

  def apply(
      client: Client
  ): UnaryLowLevelClient[Task, Request, Response] = {
    new UnaryLowLevelClient[Task, Request, Response] {
      def run[Output](request: Request)(
          cb: Response => Task[Output]
      ): Task[Output] =
        // The response is decoded in full by the callback, so the
        // connection can be released as soon as it returns.
        ZIO.scoped(client.request(request).flatMap(cb))
    }
  }
}
