# Compiling Instructions

This project uses the Gradle wrapper.
You need JDK 21 or newer.

```bash
./gradlew build        # jar goes to build/libs/
./gradlew runServer    # start a Paper 1.21.11 test server
```

`runServer` downloads Paper and PlaceholderAPI into `run/`.
It accepts the EULA automatically.
