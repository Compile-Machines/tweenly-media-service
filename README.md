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

With `R2_ENDPOINT`, `R2_BUCKET`, `R2_ACCESS_KEY_ID` and `R2_SECRET_ACCESS_KEY` set, finished videos move from `FILE_ROOT` to [Cloudflare R2](https://developers.cloudflare.com/r2/) (or any S3-compatible storage), and `/media/{id}/content` answers with a redirect to a temporary link. When R2 doesn't answer, files stay on the disk and are tried again.

It trusts whoever calls it, so only the BFF and job-service may reach it. Never open its port to the internet.

## HTTP and gRPC

| Port | For |
| --- | --- |
| 8082, HTTP | The BFF: uploads and downloads |
| 9082, gRPC (`GRPC_PORT`) | job-service: read, join and delete. The contract is `src/main/proto/media.proto` |

`mvn` makes the Java classes from the contract. After a change, copy the file to tweenly-job-service too.

## Licence

[AGPL-3.0](LICENSE). Copyright 2026 Jiano Freo. You may use, change and host it, also commercially. If you change it and let other people use it over a network, you must offer them your source code.
