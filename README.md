# Cloudeko Parent

The parent pom of the Cloudeko projects. It has the versions and the build setup that every project shares, so a
change to them is made once. Its only code is `cloudeko-parent-protoc`, a protoc plugin for native images.

## Contents

The parent has the following parts:

| Part                     | What it has                                                                                         |
| ------------------------ | --------------------------------------------------------------------------------------------------- |
| Properties               | Java 25, UTF-8, the version of each library and plugin below, and the Mandrel builder image         |
| `dependencyManagement`   | The Vert.x, Testcontainers and JUnit BOMs, AssertJ, protobuf, `proto-google-common-protos`, CEL, and the JDBC drivers of PostgreSQL, MariaDB, SQL Server and SQLite |
| `pluginManagement`       | The compiler, Surefire, Failsafe, JAR, Javadoc, Shade, Spotless, protobuf, templating and native image plugins |
| `plugins`                | The Javadoc check, with doclint `all,-missing`, on `verify`                                         |
| Profile `native`         | The `build-native` execution of `native-maven-plugin`, with the arguments that Netty needs          |
| `cloudeko-parent-protoc` | The protoc plugin that lists the generated messages of a project for native images                  |
| `distributionManagement` | `https://maven.pkg.github.com/cloudeko/<GITHUB_REPOSITORY>`                                         |
| `repositories`           | `github`, the GitHub Packages repository of the Cloudeko organization                               |

A project overrides a version by setting its property, such as `<protobuf.version>`.

## Use the parent

1. Set the parent in the root `pom.xml` of the project, and the name of its repository in `github.repository`:

   <!-- x-release-please-released-start-version -->
   ```xml
   <parent>
     <groupId>dev.cloudeko</groupId>
     <artifactId>cloudeko-parent</artifactId>
     <version>0.1.3-SNAPSHOT</version>
     <relativePath/>
   </parent>

   <properties>
     <github.repository>cloudeko-kms</github.repository>
   </properties>

   <repositories>
     <repository>
       <id>github</id>
       <url>https://maven.pkg.github.com/cloudeko/*</url>
     </repository>
   </repositories>
   ```
   <!-- x-release-please-released-end -->

   Maven reads the parent from the repositories of the project, so the project lists `github` too.

2. Add a server `github` to `~/.m2/settings.xml`. Replace `<GITHUB_USERNAME>` with your GitHub user name, and
   `<GITHUB_TOKEN>` with a GitHub token that can read packages:

   ```xml
   <servers>
     <server>
       <id>github</id>
       <username><GITHUB_USERNAME></username>
       <password><GITHUB_TOKEN></password>
     </server>
   </servers>
   ```

3. Keep `eclipse-format.xml` in the root folder of the project, and list Spotless in its build:

   ```xml
   <build>
     <plugins>
       <plugin>
         <groupId>com.diffplug.spotless</groupId>
         <artifactId>spotless-maven-plugin</artifactId>
       </plugin>
     </plugins>
   </build>
   ```

4. For a service, add the profile `native` to the module of its binary, with the name of the binary and its main
   class:

   ```xml
   <profiles>
     <profile>
       <id>native</id>
       <build>
         <plugins>
           <plugin>
             <groupId>org.graalvm.buildtools</groupId>
             <artifactId>native-maven-plugin</artifactId>
             <configuration>
               <imageName>cloudeko-kms</imageName>
               <mainClass>dev.cloudeko.kms.Main</mainClass>
             </configuration>
           </plugin>
         </plugins>
       </build>
     </profile>
   </profiles>
   ```

   A binary that needs more arguments adds them in `<buildArgs combine.children="append">`.

5. Delete from the project every version, plugin setting and profile that the parent has.

## Native images

A native image keeps only the reflection that its metadata lists. Each library has the metadata of its own classes in
its JAR, so a service that uses the library lists nothing for it.

**Messages.** A module that has `protobuf-maven-plugin` in its build gets the metadata of its messages from
`cloudeko-parent-protoc`. The plugin writes `reachability-metadata.json` to these folders of the JAR, under
`META-INF/native-image/<groupId>/<artifactId>/`:

| Folder     | Messages of                                                                    |
| ---------- | ------------------------------------------------------------------------------ |
| `protobuf` | `src/main/protobuf` and `src/main/proto`, or the `sourceDirectories` of the module |
| `schema`   | `src/main/schema`                                                              |

The metadata lists each message, its builder and each enum, and the types of other files that fields, extensions and
methods use, such as `google.protobuf.Timestamp`.

**Other classes and resources.** A library that uses reflection in another way, such as with Jackson, lists those
classes in `src/main/resources/META-INF/native-image/<groupId>/<artifactId>/reachability-metadata.json`. The same file
lists the resources that the library reads, such as SQL migrations. Add a test that fails when a class is missing from
the file.

## Build

Java 25 and Maven 3.9 or later. To install the parent into `~/.m2`, run:

```sh
mvn install
```

## License

[Apache License 2.0](LICENSE)
