import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.zip.CRC32;

import org.apache.commons.imaging.ImageFormats;
import org.apache.commons.imaging.Imaging;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import it.course.imaging.image.ImageAsset;
import it.course.imaging.image.ImageAssetRepository;
import it.course.imaging.image.ImageResponse;
import it.course.imaging.image.ImageService;
import it.course.imaging.image.UpdateImageRequest;

/**
 * RAC driver for the JML-specified backend classes ImageAsset and ImageService (Lab 5).
 *
 * No Spring context and no database: ImageService gets an in-memory repository (a dynamic proxy of
 * ImageAssetRepository) that mimics JPA, i.e. it fires @PrePersist / @PreUpdate on save, and a temporary
 * storage folder. Same conventions as LibraryRacDriver: every scenario is isolated, RAC (default options)
 * prints every violation on stdout and keeps going, and the header states what is expected:
 *   OK / CALLER (precondition broken on purpose) / B / L / S (ESC findings checked at runtime).
 */
public final class BackendRacDriver {

    @FunctionalInterface
    private interface Body {
        Object run() throws Throwable;
    }

    private static int scenarios;
    private static int javaExceptions;

    private static void scenario(final String id, final String call, final String expected, final Body body) {
        scenarios++;
        System.out.println();
        System.out.println("=== [" + id + "] " + call);
        System.out.println("    expected: " + expected);
        System.out.flush();
        try {
            final Object result = body.run();
            System.out.println("    -> result: " + describe(result));
        } catch (Throwable t) {
            if (t instanceof InvocationTargetException && t.getCause() != null) {
                t = t.getCause(); // reflective call (package-private / protected member)
            }
            javaExceptions++;
            System.out.println("    -> Java exception: " + describe(t));
        }
        System.out.flush();
    }

    private static String describe(final Object o) {
        if (o instanceof ResponseStatusException) {
            final ResponseStatusException e = (ResponseStatusException) o;
            return "ResponseStatusException " + e.getStatusCode().value() + " \"" + e.getReason() + "\"";
        }
        if (o instanceof ImageResponse) {
            final ImageResponse r = (ImageResponse) o;
            return "ImageResponse(title=\"" + r.title() + "\", description=\"" + r.description() + "\", "
                    + r.width() + "x" + r.height() + ", " + r.sizeBytes() + " bytes, originalFilename length "
                    + r.originalFilename().length() + ", createdAt " + (r.createdAt() == null ? "null" : "set") + ")";
        }
        if (o instanceof ImageAsset) {
            final ImageAsset a = (ImageAsset) o;
            return "ImageAsset(title=\"" + a.getTitle() + "\", " + a.getWidth() + "x" + a.getHeight()
                    + ", createdAt " + (a.getCreatedAt() == null ? "null" : "set")
                    + ", updatedAt " + (a.getUpdatedAt() == null ? "null" : "set") + ")";
        }
        return String.valueOf(o);
    }

    // ------------------------------------------------------------------ in-memory repository (fake JPA)

    /** Behaviour switches of the fake repository. */
    private static final class Repo implements InvocationHandler {
        final Map<UUID, ImageAsset> rows = new LinkedHashMap<>();
        boolean failOnSave;      // simulates a database failure
        boolean wrongFindById;   // simulates a buggy repository that returns another row

        @Override
        public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
            switch (method.getName()) {
                case "save": {
                    if (failOnSave) {
                        throw new IllegalStateException("simulated database failure");
                    }
                    final ImageAsset asset = (ImageAsset) args[0];
                    // JPA lifecycle: @PrePersist on new entities, @PreUpdate on persisted ones
                    lifecycle(asset, rows.containsKey(asset.getId()) ? "onUpdate" : "onCreate");
                    rows.put(asset.getId(), asset);
                    return asset;
                }
                case "findById": {
                    if (wrongFindById && !rows.isEmpty()) {
                        return Optional.of(rows.values().iterator().next());
                    }
                    return Optional.ofNullable(rows.get((UUID) args[0]));
                }
                case "delete":
                    rows.remove(((ImageAsset) args[0]).getId());
                    return null;
                case "findAllByOrderByCreatedAtDesc": {
                    final List<ImageAsset> all = new ArrayList<>(rows.values());
                    all.sort(Comparator.comparing(ImageAsset::getCreatedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())));
                    return all;
                }
                case "toString":
                    return "InMemoryImageAssetRepository";
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                default:
                    throw new UnsupportedOperationException(method.getName());
            }
        }
    }

    private static void lifecycle(final ImageAsset asset, final String callback) throws Exception {
        final Method m = ImageAsset.class.getDeclaredMethod(callback);
        m.setAccessible(true);
        m.invoke(asset);
    }

    // ------------------------------------------------------------------ fixtures

    private static Path storage;
    private static Repo repo;
    private static ImageService service;

    private static ImageAsset asset(final String title, final int width) {
        return new ImageAsset(UUID.randomUUID(), title, "Descrizione", "original.png",
                UUID.randomUUID() + ".png", "PNG", "image/png", width, 3, 4);
    }

    private static byte[] png() throws Exception {
        final BufferedImage image = new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0xFF0000);
        return Imaging.writeImageToBytes(image, ImageFormats.PNG);
    }

    /** A PNG with only IHDR + IEND: the size is declared but there are no pixels. */
    private static byte[] pngHeader(final int width, final int height) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        final ByteBuffer ihdr = ByteBuffer.allocate(13)
                .putInt(width).putInt(height).put((byte) 8).put((byte) 2).put((byte) 0).put((byte) 0).put((byte) 0);
        chunk(out, "IHDR", ihdr.array());
        chunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void chunk(final ByteArrayOutputStream out, final String type, final byte[] data) {
        final byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        final CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt(data.length).array());
        out.writeBytes(typeBytes);
        out.writeBytes(data);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private static MockMultipartFile file(final String name, final byte[] bytes) {
        return new MockMultipartFile("file", name, "image/png", bytes);
    }

    private static long storedFiles() throws Exception {
        try (var files = Files.list(storage)) {
            return files.count();
        }
    }

    /** Stores a file for an asset that is put straight into the repository (as if loaded from the DB). */
    private static ImageAsset stored(final byte[] content) throws Exception {
        final ImageAsset a = asset("Titolo", 2);
        lifecycle(a, "onCreate");
        repo.rows.put(a.getId(), a);
        Files.write(storage.resolve(a.getStorageFilename()), content);
        return a;
    }

    /**
     * Runs a scenario that breaks a precondition on purpose without letting it corrupt the shared state:
     * the repository rows are restored afterwards (an invalid row would otherwise make RAC report invariant
     * violations in every later scenario that reads it, see IS-31 and run 1).
     */
    private static Body sandboxed(final Body body) {
        return () -> {
            final Map<UUID, ImageAsset> snapshot = new LinkedHashMap<>(repo.rows);
            try {
                return body.run();
            } finally {
                repo.rows.clear();
                repo.rows.putAll(snapshot);
            }
        };
    }

    public static void main(final String[] args) throws Exception {
        storage = Path.of(args.length > 0 ? args[0] : "target/jml-rac/backend-storage").toAbsolutePath();
        Files.createDirectories(storage);
        System.out.println("BackendRacDriver - OpenJML RAC, Lab 5 (storage: temporary folder under target/)");
        imageAsset();
        imageService();
        System.out.println();
        System.out.println("=== END: " + scenarios + " scenarios, " + javaExceptions + " ended with a Java exception");
    }

    // ------------------------------------------------------------------ ImageAsset

    private static void imageAsset() {
        scenario("IA-01", "new ImageAsset(valid values) + getters", "OK (timestamps null until persisted)",
                () -> asset("Tramonto", 2));
        scenario("IA-02", "onCreate() then onUpdate()  (JPA @PrePersist / @PreUpdate)",
                "L of ESC (Instant.now unspecified): no violation expected at runtime",
                () -> {
                    final ImageAsset a = asset("Tramonto", 2);
                    lifecycle(a, "onCreate");
                    lifecycle(a, "onUpdate");
                    return a;
                });
        scenario("IA-03", "onUpdate() on a never persisted entity", "CALLER: precondition createdAt != null",
                () -> {
                    final ImageAsset a = asset("Tramonto", 2);
                    lifecycle(a, "onUpdate");
                    return a;
                });
        scenario("IA-04", "new ImageAsset(title of 121 chars)",
                "CALLER (hypothesis): the constructor does not check @Size, only the controller does",
                () -> asset("x".repeat(121), 2));
        scenario("IA-05", "new ImageAsset(width 0)", "CALLER: precondition width > 0, invariant broken",
                () -> asset("Tramonto", 0));
        scenario("IA-06", "protected ImageAsset()  (the constructor JPA uses)",
                "B by design (ESC NullField): non-null fields and invariants violated, required by JPA",
                () -> {
                    final Constructor<ImageAsset> c = ImageAsset.class.getDeclaredConstructor();
                    c.setAccessible(true);
                    final ImageAsset a = c.newInstance();
                    return "instance created, getTitle() = " + a.getTitle();
                });
        scenario("IA-07", "setTitle(121 chars)", "CALLER: precondition title.length() <= 120, invariant broken",
                () -> {
                    final ImageAsset a = asset("Tramonto", 2);
                    a.setTitle("y".repeat(121));
                    return a;
                });
        scenario("IA-08", "setDescription(null)",
                "CALLER: parameter non_null by default (update() maps a null description to \"\")",
                () -> {
                    final ImageAsset a = asset("Tramonto", 2);
                    a.setDescription(null);
                    return "description = " + a.getDescription();
                });
    }

    // ------------------------------------------------------------------ ImageService

    private static void imageService() throws Exception {
        repo = new Repo();
        final ImageAssetRepository proxy = (ImageAssetRepository) Proxy.newProxyInstance(
                ImageAssetRepository.class.getClassLoader(), new Class<?>[] {ImageAssetRepository.class}, repo);

        scenario("IS-01", "new ImageService(repository, storage)", "OK",
                () -> {
                    service = new ImageService(proxy, storage.toString());
                    return "service created";
                });
        scenario("IS-02", "new ImageService(null, storage)", "CALLER: precondition repository != null, invariant",
                () -> new ImageService(null, storage.toString()) == null ? "null" : "service created");
        scenario("IS-03", "new ImageService(repository, \"bad\\0path\")",
                "OK: InvalidPathException is allowed by signals_only RuntimeException",
                () -> new ImageService(proxy, "bad\0path"));

        // ---- upload
        final ImageResponse[] uploaded = new ImageResponse[1];
        scenario("IS-04", "upload(valid PNG, \"  Tramonto  \", \"  in montagna  \")",
                "OK: title/description trimmed, width*height <= MAX_PIXELS",
                () -> {
                    uploaded[0] = service.upload(file("tramonto.png", png()), "  Tramonto  ", "  in montagna  ");
                    return uploaded[0];
                });
        scenario("IS-05", "upload(valid PNG, original filename of 300 chars)", "OK: filename truncated to 255",
                () -> service.upload(file("a".repeat(296) + ".png", png()), "Lungo", ""));
        scenario("IS-06", "upload(empty file)", "OK: ResponseStatusException 400",
                () -> service.upload(file("empty.png", new byte[0]), "Titolo", ""));
        scenario("IS-07", "upload(random bytes)", "OK: ResponseStatusException 400 (unknown format)",
                () -> service.upload(file("x.bin", new byte[] {1, 2, 3, 4, 5, 6, 7, 8}), "Titolo", ""));
        scenario("IS-08", "upload(PNG signature + garbage)", "OK: ResponseStatusException 400 (unreadable metadata)",
                () -> service.upload(file("broken.png",
                        new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 1, 2, 3}), "Titolo", ""));
        scenario("IS-09", "upload(PNG header declaring 10000x5000)", "OK: ResponseStatusException 400 (> 40M pixels)",
                () -> service.upload(file("huge.png", pngHeader(10_000, 5_000)), "Titolo", ""));
        scenario("IS-10", "upload(valid PNG, title \"   \")",
                "CALLER: precondition isNotBlank(title); the blank title would also break the postcondition",
                sandboxed(() -> service.upload(file("blank.png", png()), "   ", "")));
        scenario("IS-11", "upload(valid PNG, title of 121 chars)", "CALLER: precondition title.length() <= 120",
                sandboxed(() -> service.upload(file("long.png", png()), "t".repeat(121), "")));
        scenario("IS-12", "upload(valid PNG) with the repository failing on save",
                "OK: RuntimeException propagated and the stored file deleted (deleteQuietly)",
                () -> {
                    final long before = storedFiles();
                    repo.failOnSave = true;
                    try {
                        service.upload(file("fail.png", png()), "Titolo", "");
                        return "no exception?!";
                    } catch (final RuntimeException e) {
                        return e + "; stored files before/after: " + before + "/" + storedFiles();
                    } finally {
                        repo.failOnSave = false;
                    }
                });

        // ---- read
        scenario("IS-13", "findAll()", "OK (non-null list)", () -> service.findAll().size() + " images");
        scenario("IS-14", "findById(existing id)", "OK, including the RAC-only clause \\result.id().equals(id)",
                () -> service.findById(uploaded[0].id()));
        scenario("IS-15", "findById(unknown id)", "OK: ResponseStatusException 404",
                () -> service.findById(UUID.randomUUID()));
        scenario("IS-16", "findById(id of an entity never persisted: timestamps null)",
                "S fixed after ESC (ImageResponse timestamps nullable): no violation expected",
                () -> {
                    final ImageAsset a = asset("Mai salvato", 2);
                    repo.rows.put(a.getId(), a);
                    return service.findById(a.getId());
                });
        scenario("IS-17", "findById(id) with a buggy repository returning another row",
                "violation of the RAC-only clause \\result.getId().equals(id) (getAsset) and \\result.id().equals(id)",
                () -> {
                    repo.wrongFindById = true;
                    try {
                        return service.findById(UUID.randomUUID());
                    } finally {
                        repo.wrongFindById = false;
                    }
                });

        // ---- update
        scenario("IS-18", "update(id, (\"  Nuovo  \", null))", "OK: title trimmed, null description -> \"\"",
                () -> service.update(uploaded[0].id(), new UpdateImageRequest("  Nuovo  ", null)));
        scenario("IS-19", "update(id, (\"Nuovo\", \"  testo  \"))", "OK: description trimmed",
                () -> service.update(uploaded[0].id(), new UpdateImageRequest("Nuovo", "  testo  ")));
        scenario("IS-20", "update(unknown id, ...)", "OK: ResponseStatusException 404",
                () -> service.update(UUID.randomUUID(), new UpdateImageRequest("Nuovo", null)));
        // IS-21/22 work on a throwaway stored asset, so the broken title never reaches the shared one
        scenario("IS-21", "update(id, (\"   \", null))", "CALLER: precondition isNotBlank(request.title())",
                sandboxed(() -> service.update(stored(png()).getId(), new UpdateImageRequest("   ", null))));
        scenario("IS-22", "update(id, (title of 121 chars, null))",
                "CALLER: precondition title.length() <= 120 (then setTitle's precondition and the invariant)",
                sandboxed(() -> service.update(stored(png()).getId(), new UpdateImageRequest("u".repeat(121), null))));

        // ---- content / convertToPng
        scenario("IS-23", "content(id)", "OK: sizeBytes > 0",
                () -> {
                    final ImageService.ImageContent c = service.content(uploaded[0].id());
                    return c.filename() + ", " + c.mediaType() + ", " + c.sizeBytes() + " bytes";
                });
        scenario("IS-24", "content(id) with the file missing on disk", "OK: ResponseStatusException 500",
                () -> {
                    final ImageAsset a = stored(png());
                    Files.delete(storage.resolve(a.getStorageFilename()));
                    return service.content(a.getId());
                });
        scenario("IS-25", "convertToPng(id of a PNG)",
                "L of ESC (writeImageToBytes, endsWith unspecified): no violation expected",
                () -> service.convertToPng(uploaded[0].id()));
        scenario("IS-26", "convertToPng(id of a file with garbage bytes)", "OK: ResponseStatusException 422",
                () -> service.convertToPng(stored(new byte[] {1, 2, 3, 4}).getId()));
        scenario("IS-27", "convertToPng(id) with the file missing on disk", "OK: ResponseStatusException 500 (IOException)",
                () -> {
                    final ImageAsset a = stored(png());
                    Files.delete(storage.resolve(a.getStorageFilename()));
                    return service.convertToPng(a.getId());
                });
        scenario("IS-28", "convertToPng(id of a PNG header declaring 20000x20000 pixels)",
                "hypothesis: AllocationRequestException (ImagingRuntimeException) is not caught -> generic 500; "
                        + "signals_only RuntimeException admits it, so no violation (spec too weak to see it)",
                () -> service.convertToPng(stored(pngHeader(20_000, 20_000)).getId()));

        // ---- delete
        scenario("IS-29", "delete(id)", "OK: row and stored file removed",
                () -> {
                    final ImageAsset a = repo.rows.get(uploaded[0].id());
                    final Path f = storage.resolve(a.getStorageFilename());
                    service.delete(a.getId());
                    return "row present: " + repo.rows.containsKey(a.getId()) + ", file present: " + Files.exists(f);
                });
        scenario("IS-30", "delete(unknown id)", "OK: ResponseStatusException 404",
                () -> {
                    service.delete(UUID.randomUUID());
                    return "deleted";
                });
        scenario("IS-31", "upload(title of 121 chars) then findAll()",
                "CALLER, then propagation: the invalid row reaches the repository and RAC reports the broken "
                        + "invariant at every later access (what happened by accident in run 1)",
                sandboxed(() -> {
                    service.upload(file("long.png", png()), "t".repeat(121), "");
                    System.out.println("    -- upload done, now findAll()");
                    return service.findAll().size() + " images";
                }));
    }

    private BackendRacDriver() {
    }
}
