package caveqol.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.concurrent.CompletableFuture;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/**
 * Aggiornamento della mod dal gioco. Il server manda "update <versione> <sha256>
 * [novità]"; se è più nuova della nostra compare in chat un messaggio con il
 * pulsante (/caveqol update), subito e poi ogni ora. Il jar si scarica sempre da URL,
 * mai da un indirizzo mandato dal server, e prende il posto di quello vecchio alla
 * chiusura del gioco (ModSwap).
 */
final class Updater {
	/** Link fisso del jar in Dropbox (tools/publish_mod.py ci mette la versione nuova). */
	static final String URL = "https://www.dropbox.com/scl/fi/tpcj6b31bsmkn6i76j04d/Cave-QoL.jar?rlkey=yk2pxeh5tozlx32gf1slqlhir&dl=1";
	private static final long HOUR = 3_600_000_000_000L;
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("caveqol-update.jar");

	private enum State { NONE, FOUND, LOADING, READY }

	private static volatile State state = State.NONE;
	private static String version = "";
	private static String sha = "";
	private static String news = "";
	private static long next;

	static void start() {
		// resto dell'aggiornamento di prima: ormai siamo la versione nuova
		try {
			Files.deleteIfExists(FILE);
			Files.deleteIfExists(FILE.resolveSibling("caveqol-remove.jar"));
		} catch (IOException e) {
			CaveQol.LOGGER.warn("Aggiornamento vecchio non cancellato: {}", e.toString());
		}
	}

	static void handle(String line) {
		String[] p = line.trim().split(" ", 3);
		if (URL.isEmpty() || p.length < 2 || !p[0].matches("[0-9][0-9.]{0,15}") || !p[1].matches("[0-9a-f]{64}") || !newer(p[0])) {
			return;
		}
		if (state == State.LOADING || p[1].equals(sha)) {
			return;
		}
		version = p[0];
		sha = p[1];
		news = p.length > 2 ? p[2] : "";
		state = State.FOUND;
		// qualche secondo dopo l'ingresso, quando la chat si è calmata
		next = System.nanoTime() + 5_000_000_000L;
	}

	static void tick(Minecraft mc) {
		if (state != State.FOUND && state != State.READY || mc.player == null || System.nanoTime() - next < 0 || !CaveQol.onCaveServer()) {
			return;
		}
		next = System.nanoTime() + HOUR;
		if (!Config.get().updateMessages) {
			return;
		}
		if (state == State.READY) {
			ready();
			return;
		}
		say("§fVersion " + version + " is available!" + (news.isEmpty() ? "" : " §7" + news));
		Component button = Component.literal("§a§l[UPDATE NOW]").withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/caveqol update"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Downloads version " + version + ".\n§7It is installed when you close the game."))));
		chat(Component.literal("  ").append(button));
	}

	/** Pulsante in chat, o /caveqol update. */
	static void update() {
		switch (state) {
			case NONE -> say("§7You already have the latest version.");
			case LOADING -> say("§7The update is still downloading...");
			case READY -> ready();
			case FOUND -> {
				Path jar = jar();
				if (jar == null) {
					say("§cThis copy of the mod can't update itself.");
					return;
				}
				state = State.LOADING;
				say("§7Downloading version " + version + "...");
				CompletableFuture.runAsync(() -> {
					String problem = null;
					try {
						download();
						swap(jar);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
						problem = "interrupted";
					} catch (Exception e) {
						CaveQol.LOGGER.error("Aggiornamento non riuscito", e);
						problem = e instanceof IOException && e.getMessage() != null ? e.getMessage() : "unknown error";
					}
					String failed = problem;
					Minecraft.getInstance().execute(() -> {
						if (failed == null) {
							state = State.READY;
							next = System.nanoTime() + HOUR;
							ready();
						} else {
							state = State.FOUND;
							say("§cThe update failed (" + failed + "). §7Try again with §e/caveqol update§7.");
						}
					});
				});
			}
		}
	}

	private static void ready() {
		say("§aVersion " + version + " is ready! §fClose Minecraft and open it again to use it.");
	}

	private static void download() throws Exception {
		try (HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()) {
			HttpResponse<byte[]> answer = client.send(HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(90)).build(), HttpResponse.BodyHandlers.ofByteArray());
			if (answer.statusCode() != 200) {
				throw new IOException("error " + answer.statusCode());
			}
			String found = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(answer.body()));
			if (!found.equals(sha)) {
				throw new IOException("the file is not the right one");
			}
			Files.write(FILE, answer.body());
		}
	}

	/** Avvia ModSwap dal jar appena scaricato: aspetta che questo gioco si chiuda. */
	private static void swap(Path jar) throws IOException {
		new ProcessBuilder(java(), "-Xmx32m", "-cp", FILE.toAbsolutePath().toString(), ModSwap.class.getName(),
				Long.toString(ProcessHandle.current().pid()), FILE.toAbsolutePath().toString(), jar.toString(),
				jar.resolveSibling("caveqol-" + version + ".jar").toString())
				.redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
	}

	static String java() {
		boolean windows = System.getProperty("os.name").toLowerCase().contains("win");
		return Path.of(System.getProperty("java.home"), "bin", windows ? "javaw.exe" : "java").toString();
	}

	private static boolean newer(String found) {
		try {
			Version mine = FabricLoader.getInstance().getModContainer(CaveQol.MOD_ID).orElseThrow().getMetadata().getVersion();
			return Version.parse(found).compareTo(mine) > 0;
		} catch (VersionParsingException e) {
			return false;
		}
	}

	/** Il jar da cui gira la mod, o null (per esempio in sviluppo). */
	private static Path jar() {
		return jar(CaveQol.MOD_ID);
	}

	static Path jar(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).orElseThrow().getOrigin().getPaths().stream()
				.filter(p -> p.toString().endsWith(".jar") && Files.isRegularFile(p)).findFirst().map(Path::toAbsolutePath).orElse(null);
	}

	static void say(String text) {
		chat(Component.literal("§b§lCave QoL §8» " + text));
	}

	static void chat(Component text) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(text);
	}
}
