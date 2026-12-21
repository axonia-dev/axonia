package dev.axonia.installation.domain;

import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;

/** A released version of axonia, ordered as semantic versions are, never as text. */
public record ReleaseVersion(int major, int minor, int patch, String preRelease) implements Comparable<ReleaseVersion> {

    private static final Pattern TAG = Pattern
            .compile("v?(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})(?:-([0-9A-Za-z.-]{1,64}))?");

    private static final Pattern NUMERIC = Pattern.compile("\\d{1,9}");

    private static final Comparator<ReleaseVersion> ORDER = Comparator.comparingInt(ReleaseVersion::major)
            .thenComparingInt(ReleaseVersion::minor).thenComparingInt(ReleaseVersion::patch)
            .thenComparing(ReleaseVersion::preRelease, ReleaseVersion::comparePreReleases);

    public static Optional<ReleaseVersion> parse(String tag) {

        var matcher = TAG.matcher(tag == null ? "" : tag);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        var preRelease = matcher.group(4) == null ? "" : matcher.group(4);
        if (preRelease.startsWith(".") || preRelease.endsWith(".") || preRelease.contains("..")) {
            return Optional.empty();
        }
        return Optional.of(new ReleaseVersion(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)), preRelease));
    }

    public boolean isPreRelease() {

        return !preRelease.isEmpty();
    }

    @Override
    public int compareTo(ReleaseVersion other) {

        return ORDER.compare(this, other);
    }

    @Override
    public String toString() {

        var release = major + "." + minor + "." + patch;
        return isPreRelease() ? release + "-" + preRelease : release;
    }

    /** A release sorts after each of its pre-releases; identifiers compare one by one, numbers as numbers. */
    private static int comparePreReleases(String left, String right) {

        if (left.isEmpty() || right.isEmpty()) {
            return Boolean.compare(left.isEmpty(), right.isEmpty());
        }
        var leftIds = left.split("\\.");
        var rightIds = right.split("\\.");
        for (var i = 0; i < Math.min(leftIds.length, rightIds.length); i++) {
            var compared = compareIdentifiers(leftIds[i], rightIds[i]);
            if (compared != 0) {
                return compared;
            }
        }
        return Integer.compare(leftIds.length, rightIds.length);
    }

    private static int compareIdentifiers(String left, String right) {

        var leftNumeric = NUMERIC.matcher(left).matches();
        var rightNumeric = NUMERIC.matcher(right).matches();
        if (leftNumeric && rightNumeric) {
            return Integer.compare(Integer.parseInt(left), Integer.parseInt(right));
        }
        if (leftNumeric != rightNumeric) {
            return leftNumeric ? -1 : 1;
        }
        return left.compareTo(right);
    }
}
