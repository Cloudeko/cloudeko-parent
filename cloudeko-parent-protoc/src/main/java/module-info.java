/**
 * The protoc plugin that writes the reflection metadata of generated messages for native images.
 */
module dev.cloudeko.parent.protoc {
  requires com.google.protobuf;
  requires io.vertx.core;
}
