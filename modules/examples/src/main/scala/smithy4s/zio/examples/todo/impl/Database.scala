package smithy4s.zio.examples.todo.impl

import zio.Task

trait Database[A] {

  /** Stores the value built from a newly generated key and returns it. */
  def insert(make: String => A): Task[A]
  def get(id: String): Task[Option[A]]
  def update(id: String, a: A): Task[Unit]
  def delete(id: String): Task[Unit]
  def list(): Task[List[A]]
  def deleteAll(): Task[Unit]
  def count(): Task[Int]

}
