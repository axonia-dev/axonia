package dev.axonia;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The image an installation runs: built from the open reactor alone, it runs the Self-hosted application's jar as a
 * numeric user, and keeps uploaded images in a directory that user owns, where compose and the chart mount a volume.
 */
class SelfHostedImageBuildContextTest {

    private static final String DOCKERFILE = "backend/selfhosted-app/Dockerfile";

    /** Where release.yml lives in this repository, and where it lives in the public tree exported from it. */
    private static final String OPEN_RELEASE_WORKFLOW = "open/root/.github/workflows/release.yml";

    private static final String RELEASE_WORKFLOW = ".github/workflows/release.yml";

    private static final String TEXT = read(DOCKERFILE);

    /** The stage the image runs: everything after the last {@code FROM}. */
    private static final String RUNTIME = TEXT.substring(Pattern.compile("(?m)^FROM\\s").matcher(TEXT).results()
            .map(MatchResult::start).reduce((first, second) -> second).orElseThrow());

    /** Paths under {@code backend/}, the build context, that only the Cloud's tree holds. */
    private static final List<Path> CLOUD_PATHS = List.of(Path.of("cloud"), Path.of("cloud/pom.xml"),
            Path.of("cloud/src/main/java/dev/axonia/AxoniaApplication.java"));

    @Test
    void everyPathThePackagedBuildReadsIsCopiedIntoTheImage() throws Exception {

        assertThat(DockerfileBuildContext.violations(DOCKERFILE)).as(
                "%s runs `package -DskipTests` on what it copies, so these reach for files the image does not have.",
                DOCKERFILE).isEmpty();
    }

    @Test
    void runsTheSelfHostedApplicationsJar() throws Exception {

        assertThat(DockerfileBuildContext.jarsTheBuildWrites(DOCKERFILE))
                .containsExactly("selfhosted-app/target/axonia-selfhosted-1.0-SNAPSHOT.jar");
    }

    @Test
    void copiesNothingOfTheCloud() {

        assertThat(TEXT).doesNotContain("cloud/");
    }

    /** What reaches the build is the context its dockerignore lets in, whatever the Dockerfile copies. */
    @Test
    void itsContextLetsInNothingOfTheCloud() {

        var rules = read(DOCKERFILE + ".dockerignore").lines().map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
        var reincluded = rules.stream().filter(rule -> rule.startsWith("!"))
                .map(rule -> rule.substring(1).replaceAll("^/+|/+$", "")).toList();

        assertThat(rules).as("the allowlist first excludes everything").first().isEqualTo("*");
        assertThat(reincluded).isNotEmpty().allSatisfy(pattern -> assertThat(CLOUD_PATHS)
                .noneMatch(FileSystems.getDefault().getPathMatcher("glob:" + pattern)::matches));
    }

    @Test
    void runsAsANumericUserThatIsNotRoot() {

        assertThat(user()).matches("[1-9][0-9]*:[1-9][0-9]*");
    }

    @Test
    void theImageItRunsWorksInApp() {

        assertThat(RUNTIME).containsPattern("(?m)^WORKDIR /app$");
    }

    @Test
    void keepsImagesInADirectoryItsUserOwns() {

        var media = single("^ENV MEDIA_LOCAL_PATH=(\\S+)$");

        assertThat(media).isEqualTo("/var/lib/axonia/media");
        assertThat(RUNTIME).as("the stage the image runs").contains("mkdir -p " + media)
                .contains("chown " + user() + " " + media);
    }

    private static String user() {

        return single("^USER (\\S+)$");
    }

    private static String single(String regex) {

        var matches = Pattern.compile(regex, Pattern.MULTILINE).matcher(TEXT).results().toList();
        assertThat(matches).as(regex).hasSize(1);
        return matches.getFirst().group(1);
    }

    /**
     * A release's image builds hand the version, commit and commit time over by name: release.yml's build arguments,
     * each declared by the backend Dockerfile, passed on as a -D property that switches on a pom profile. A name that
     * drifts on one side makes every published image an unreleased one, which no other build would notice.
     */
    @Test
    void theReleaseBuildArgumentsReachTheJarsBuildInfo() {

        var workflow = read(Files.exists(RepositoryRoot.resolve().resolve(OPEN_RELEASE_WORKFLOW))
                ? OPEN_RELEASE_WORKFLOW
                : RELEASE_WORKFLOW);
        var arguments = Pattern.compile("--build-arg \"([A-Z_]+)=").matcher(workflow).results()
                .map(match -> match.group(1)).collect(Collectors.toSet());
        var properties = Pattern.compile("\\$\\{([A-Z_]+):\\+\"-D([a-z.-]+)=\\$\\1\"}").matcher(TEXT).results()
                .collect(Collectors.toMap(match -> match.group(1), match -> match.group(2)));
        var pom = read("backend/selfhosted-app/pom.xml");
        var edge = read("selfhosted-edge/Dockerfile");

        assertThat(arguments).containsExactlyInAnyOrder("AXONIA_VERSION", "AXONIA_REVISION", "AXONIA_RELEASED_AT");
        assertThat(arguments).allSatisfy(name -> assertThat(TEXT).containsPattern("(?m)^ARG " + name + "=$"));
        assertThat(properties.keySet()).isEqualTo(arguments);
        assertThat(properties.values()).allSatisfy(property -> assertThat(pom)
                .containsPattern("<activation>\\s*<property>\\s*<name>" + Pattern.quote(property) + "</name>"));
        assertThat(List.of("AXONIA_VERSION", "AXONIA_REVISION"))
                .allSatisfy(name -> assertThat(edge).containsPattern("(?m)^ARG " + name + "=$"));
    }

    private static String read(String path) {

        try {
            return Files.readString(RepositoryRoot.file(path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
