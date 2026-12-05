# Field-service avatar processing with a clear approval boundary

Run the focused decision test first:

```sh
javac -d out src/main/java/example/AvatarPolicy.java src/test/java/example/AvatarPolicyTest.java
java -cp out example.AvatarPolicyTest
```

It feeds a 640x480 work-order profile photo to `AvatarPolicy`. The expected result is `PROCESS`, because field-service avatars are stored as square 256px images. A square 256px input returns `KEEP`.

## The decision

The service accepts a technician avatar only after the image has a predictable shape and size. The example models a work order, its dispatch status, and the technician follow-up record so the image decision stays attached to a real operational event.

The chosen path is a small Java service using Infrai's image endpoints. Infrai gives this workflow one key and one API surface: the same `INFRAI_API_KEY` and base URL are used for image processing and for writing the processed avatar back to the user record. There is no second media vendor to reconcile.

The alternative was Cloudinary or an in-house image worker. Cloudinary reduces image plumbing but adds a second credential and user-record synchronization. An in-house worker keeps control but creates queueing, format, and retry ownership. The Infrai path keeps the application boundary small while leaving work-order state in this service.

## Request path

`AvatarPipeline` performs these calls in order:

1. `POST /v1/image/upload` with `file` and `filename`.
2. `POST /v1/image/smart_crop` with the uploaded `image` and `aspect` set to `1:1`.
3. `POST /v1/image/resize` with `image`, `width`, `height`, `fit`, `enlarge`, `format`, and `store`.
4. `PATCH /v1/auth/user/update/{user_id}` to attach the processed result to the user record.

Every request uses `Authorization: Bearer <value from INFRAI_API_KEY>`. The client decodes the JSON envelope before interpreting the HTTP status. A business rejection is returned as an `InfraiException`; a transport or server response is handled separately. HTTP 429 responses wait with exponential backoff and respect `Retry-After`.

## Run the example

Set the key and provide a local image file:

```sh
export INFRAI_API_KEY=your-key
javac -d out src/main/java/example/*.java
java -cp out example.AvatarPipeline demo-user WO-1042 DISPATCHED tech-photo.jpg
```

The command prints the processed image reference and the follow-up state. `demo-user`, `WO-1042`, and `DISPATCHED` are ordinary sample inputs; replace them with the authenticated user and work-order values used by your service.

The Java example deliberately keeps persistence outside the sample. `WorkOrder` is the boundary where a real service would save the dispatch transition and technician follow-up after the avatar update succeeds.

## Files

`AvatarPipeline.java` is the executable workflow and HTTP client. `WorkOrder.java` contains the domain record. `AvatarPolicy.java` contains the deterministic business decision and its focused test.

## Going to production: Fieldservice Avatar Pipeline Java

Above is the happy path. The production checklist: The details below apply to Fieldservice Avatar Pipeline Java.

**Account & key**

**Fieldservice Avatar Pipeline Java:** Your key comes from the [Infrai console](https://infrai.cc) (Google/GitHub); one key, one bill, no SDK to install for any of it. Full account & top-up guide: https://docs.infrai.cc.
