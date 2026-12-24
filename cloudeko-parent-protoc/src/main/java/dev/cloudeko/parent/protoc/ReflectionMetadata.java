package dev.cloudeko.parent.protoc;

import com.google.protobuf.Descriptors.Descriptor;
import com.google.protobuf.Descriptors.EnumDescriptor;
import com.google.protobuf.Descriptors.FieldDescriptor;
import com.google.protobuf.Descriptors.FileDescriptor;
import com.google.protobuf.GeneratorNames;
import io.vertx.core.json.JsonArray;
import io.vertx.core.json.JsonObject;
import java.util.Set;
import java.util.TreeSet;

/**
 * The classes whose methods protobuf-java calls by reflection. They are each message, its builder and each enum of the
 * files, and those of other files that their fields, extensions and methods use, such as
 * {@code google.protobuf.Timestamp}.
 */
final class ReflectionMetadata {

  private final Set<String> types = new TreeSet<>();

  void add(FileDescriptor file) {
    file.getMessageTypes().forEach(this::add);
    file.getEnumTypes().forEach(this::add);
    file.getExtensions().forEach(this::addExtension);
    file.getServices().stream().flatMap(service -> service.getMethods().stream()).forEach(method -> {
      add(method.getInputType());
      add(method.getOutputType());
    });
  }

  boolean isEmpty() {
    return types.isEmpty();
  }

  JsonObject toJson() {
    JsonArray reflection = new JsonArray();
    types.forEach(type -> reflection.add(new JsonObject().put("type", type).put("allPublicMethods", true)));
    return new JsonObject().put("reflection", reflection);
  }

  private void add(Descriptor message) {
    if (message.getOptions().getMapEntry()) {
      message.getFields().forEach(this::addType);
      return;
    }
    String name = GeneratorNames.getBytecodeClassName(message);
    if (types.add(name)) {
      types.add(name + "$Builder");
      message.getNestedTypes().forEach(this::add);
      message.getEnumTypes().forEach(this::add);
      message.getExtensions().forEach(this::addExtension);
      message.getFields().forEach(this::addType);
    }
  }

  private void add(EnumDescriptor type) {
    types.add(GeneratorNames.getBytecodeClassName(type));
  }

  private void addType(FieldDescriptor field) {
    switch (field.getJavaType()) {
      case MESSAGE -> add(field.getMessageType());
      case ENUM -> add(field.getEnumType());
      default -> {
      }
    }
  }

  /** Adds an extension. The generated {@code registerAllExtensions} finds {@code ExtensionRegistry.add} by reflection. */
  private void addExtension(FieldDescriptor extension) {
    types.add("com.google.protobuf.Extension");
    types.add("com.google.protobuf.ExtensionRegistry");
    add(extension.getContainingType());
    addType(extension);
  }
}
