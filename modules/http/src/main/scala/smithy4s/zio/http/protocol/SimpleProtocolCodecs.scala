package smithy4s.zio.http.protocol

import smithy4s.client.*
import smithy4s.server.UnaryServerCodecs
import zio.{RIO, Task}
import zio.http.{Request, Response, URL}

// scalafmt: { maxColumn = 120 }
trait SimpleProtocolCodecs {
  def makeClientCodecs(baseUri: URL): UnaryClientCodecs.Make[Task, Request, Response]
  def makeServerCodecs[R]: UnaryServerCodecs.Make[RIO[R, *], Request, Response]

}
