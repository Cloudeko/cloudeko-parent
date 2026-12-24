package dev.cloudeko.parent.protoc;

import com.google.protobuf.DescriptorProtos.Edition;
import com.google.protobuf.DescriptorProtos.FileDescriptorProto;
import com.google.protobuf.Descriptors.DescriptorValidationException;
import com.google.protobuf.Descriptors.FileDescriptor;
import com.google.protobuf.compiler.PluginProtos.CodeGeneratorRequest;
import com.google.protobuf.compiler.PluginProtos.CodeGeneratorResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The protoc plugin. It writes one {@code reachability-metadata.json} for the files that protoc generates, in the
 * folder of {@code META-INF/native-image} that its parameter names, such as
 * {@code dev.cloudeko/cloudeko-kms-api/protobuf}.
 */
public final class NativeMetadataGenerator {

  private static final String FOLDER = "META-INF/native-image/";

  /**
   * Reads the request of protoc from the standard input and writes the response to the standard output.
   *
   * @param arguments none
   * @throws IOException if the request cannot be read or the response cannot be written
   */
  public static void main(String[] arguments) throws IOException {
    new NativeMetadataGenerator().generate(CodeGeneratorRequest.parseFrom(System.in)).writeTo(System.out);
  }

  CodeGeneratorResponse generate(CodeGeneratorRequest request) {
    CodeGeneratorResponse.Builder response = CodeGeneratorResponse.newBuilder()
        .setSupportedFeatures(CodeGeneratorResponse.Feature.FEATURE_PROTO3_OPTIONAL_VALUE
            | CodeGeneratorResponse.Feature.FEATURE_SUPPORTS_EDITIONS_VALUE)
        .setMinimumEdition(Edition.EDITION_PROTO2_VALUE).setMaximumEdition(Edition.EDITION_2024_VALUE);
    if (request.getParameter().isBlank()) {
      return response.setError("The plugin needs the folder of the metadata as its option, such as "
          + "dev.cloudeko/cloudeko-kms-api/protobuf.").build();
    }
    ReflectionMetadata metadata = new ReflectionMetadata();
    try {
      Map<String, FileDescriptor> files = files(request);
      request.getFileToGenerateList().forEach(name -> metadata.add(files.get(name)));
    } catch (DescriptorValidationException invalid) {
      return response.setError(invalid.getMessage()).build();
    }
    if (!metadata.isEmpty()) {
      response.addFile(CodeGeneratorResponse.File.newBuilder()
          .setName(FOLDER + request.getParameter() + "/reachability-metadata.json")
          .setContent(metadata.toJson().encodePrettily() + "\n"));
    }
    return response.build();
  }

  private Map<String, FileDescriptor> files(CodeGeneratorRequest request) throws DescriptorValidationException {
    Map<String, FileDescriptor> files = new LinkedHashMap<>();
    for (FileDescriptorProto file : request.getProtoFileList()) {
      files.put(file.getName(), FileDescriptor.buildFrom(file, file.getDependencyList().stream().map(files::get)
          .toArray(FileDescriptor[]::new)));
    }
    return files;
  }
}
