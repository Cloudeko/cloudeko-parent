package dev.cloudeko.parent.protoc;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.protobuf.DescriptorProtos.FileDescriptorProto;
import com.google.protobuf.Descriptors.FileDescriptor;
import com.google.protobuf.EmptyProto;
import com.google.protobuf.compiler.PluginProtos.CodeGeneratorRequest;
import com.google.protobuf.compiler.PluginProtos.CodeGeneratorResponse;
import dev.cloudeko.parent.protoc.plant.PlantProto;
import dev.cloudeko.parent.protoc.plant.ServiceProto;
import dev.cloudeko.parent.protoc.plant.Units;
import io.vertx.core.json.JsonObject;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NativeMetadataGeneratorTest {

  private static final String PLANT = "dev.cloudeko.parent.protoc.plant.";
  private static final FileDescriptor PLANTS = PlantProto.getDescriptor();

  private static void collect(FileDescriptor file, Set<FileDescriptor> files) {
    file.getDependencies().forEach(dependency -> collect(dependency, files));
    files.add(file);
  }

  private static CodeGeneratorRequest.Builder request(FileDescriptor... generated) {
    Set<FileDescriptor> files = new LinkedHashSet<>();
    Stream.of(generated).forEach(file -> collect(file, files));
    return CodeGeneratorRequest.newBuilder().setParameter("dev.cloudeko/plant/protobuf")
        .addAllProtoFile(files.stream().map(FileDescriptor::toProto).toList())
        .addAllFileToGenerate(Stream.of(generated).map(FileDescriptor::getName).toList());
  }

  private static List<String> types(FileDescriptor... generated) {
    CodeGeneratorResponse response = new NativeMetadataGenerator().generate(request(generated).build());
    return new JsonObject(response.getFile(0).getContent()).getJsonArray("reflection").stream()
        .map(entry -> ((JsonObject) entry).getString("type")).toList();
  }

  @Test
  @DisplayName("Writes one file in the folder of the option")
  void writeFile() {
    CodeGeneratorResponse response = new NativeMetadataGenerator().generate(request(PLANTS, Units.getDescriptor())
        .build());

    assertThat(response.hasError()).isFalse();
    assertThat(response.getFileList()).singleElement().satisfies(file -> assertThat(file.getName())
        .isEqualTo("META-INF/native-image/dev.cloudeko/plant/protobuf/reachability-metadata.json"));
  }

  @Test
  @DisplayName("Opens the methods of every type")
  void openMethods() {
    CodeGeneratorResponse response = new NativeMetadataGenerator().generate(request(PLANTS).build());

    assertThat(new JsonObject(response.getFile(0).getContent()).getJsonArray("reflection")).allSatisfy(
        entry -> assertThat(((JsonObject) entry).getBoolean("allPublicMethods")).isTrue());
  }

  @Test
  @DisplayName("Lists messages, nested messages, their builders and enums")
  void listOwnTypes() {
    assertThat(types(PLANTS)).contains(PLANT + "Pump", PLANT + "Pump$Builder", PLANT + "Pump$Motor", PLANT
        + "Pump$Motor$Builder", PLANT + "Pump$State", PLANT + "Valve", PLANT + "Valve$Builder", PLANT + "Medium");
  }

  @Test
  @DisplayName("Lists the types of other files that a field, a map value or a nested message uses")
  void listUsedTypes() {
    assertThat(types(PLANTS)).contains("com.google.protobuf.Timestamp", "com.google.protobuf.Timestamp$Builder",
        "com.google.protobuf.Int32Value", "com.google.protobuf.Value", "com.google.protobuf.ListValue",
        "com.google.protobuf.NullValue", PLANT + "Units$Unit");
  }

  @Test
  @DisplayName("Leaves out types of other files that nothing uses, and the entries of maps")
  void leaveOutUnused() {
    assertThat(types(PLANTS)).doesNotContain(PLANT + "Units$Conversion", "com.google.protobuf.StringValue")
        .noneMatch(type -> type.contains("Entry"));
  }

  @Test
  @DisplayName("Lists the message that an extension extends, and the registry that takes the extension")
  void listExtension() {
    assertThat(types(PLANTS)).contains("com.google.protobuf.DescriptorProtos$FieldOptions",
        "com.google.protobuf.DescriptorProtos$FieldOptions$JSType", "com.google.protobuf.Extension",
        "com.google.protobuf.ExtensionRegistry", PLANT + "Label");
    assertThat(types(Units.getDescriptor())).containsExactly(PLANT + "Units$Conversion", PLANT
        + "Units$Conversion$Builder", PLANT + "Units$Unit");
  }

  @Test
  @DisplayName("Names only classes that exist, each once")
  void nameClasses() {
    assertThat(types(PLANTS, Units.getDescriptor())).doesNotHaveDuplicates().allSatisfy(type -> assertThat(Class
        .forName(type)).isNotNull());
  }

  @Test
  @DisplayName("Lists the messages that a method takes and gives")
  void listMethodTypes() {
    assertThat(types(ServiceProto.getDescriptor())).containsExactly("com.google.protobuf.Empty",
        "com.google.protobuf.Empty$Builder", "com.google.protobuf.Timestamp", "com.google.protobuf.Timestamp$Builder");
  }

  @Test
  @DisplayName("Writes no file for protos without types")
  void writeNothing() {
    CodeGeneratorRequest request = CodeGeneratorRequest.newBuilder().setParameter("dev.cloudeko/plant/protobuf")
        .addProtoFile(FileDescriptorProto.newBuilder().setName("empty.proto")).addFileToGenerate("empty.proto").build();

    assertThat(new NativeMetadataGenerator().generate(request).getFileList()).isEmpty();
  }

  @Test
  @DisplayName("Gives the same metadata for any order of the files")
  void ignoreOrder() {
    assertThat(types(PLANTS, EmptyProto.getDescriptor())).isEqualTo(types(EmptyProto.getDescriptor(), PLANTS));
  }

  @Test
  @DisplayName("Reports a missing folder")
  void reportMissingFolder() {
    CodeGeneratorResponse response = new NativeMetadataGenerator().generate(request(PLANTS).clearParameter().build());

    assertThat(response.getError()).startsWith("The plugin needs the folder of the metadata as its option");
    assertThat(response.getFileList()).isEmpty();
  }

  @Test
  @DisplayName("Reports protos that protobuf-java refuses")
  void reportInvalidProto() {
    CodeGeneratorRequest.Builder request = request(Units.getDescriptor());
    request.getProtoFileBuilder(0).getMessageTypeBuilder(0).getFieldBuilder(0).setTypeName("Missing").clearType();

    assertThat(new NativeMetadataGenerator().generate(request.build()).getError()).contains("Missing");
  }

  @Test
  @DisplayName("Accepts optional fields and every edition")
  void supportFeatures() {
    CodeGeneratorResponse response = new NativeMetadataGenerator().generate(request(PLANTS).build());

    assertThat(response.getSupportedFeatures()).isEqualTo(3);
    assertThat(response.getMinimumEdition()).isLessThanOrEqualTo(response.getMaximumEdition());
  }
}
