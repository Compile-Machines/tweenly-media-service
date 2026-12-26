# tweenly-media-service

Part of [Tweenly](https://github.com/Compile-Machines/tweenly-aiws). Stores the files, reads video information and joins finished chunks: Spring Boot 4, Java 17 and FFmpeg. Database: `media_db`.

## Run it

You need Java 17, Maven, FFmpeg and a PostgreSQL database. Put your settings in `env.properties` (git ignores it):

```properties
DB_URL=jdbc:postgresql://HOST/media_db?user=USER&password=PASSWORD&sslmode=require
FILE_ROOT=/data
```

```sh
mvn spring-boot:run
mvn test
```

It trusts whoever calls it, so only the BFF and job-service may reach it. Never open its port to the internet.

## Licence

[AGPL-3.0](LICENSE). Copyright 2026 Jiano Freo. You may use, change and host it, also commercially. If you change it and let other people use it over a network, you must offer them your source code.
