package com.hireready.hireready.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Finds facts in a rewritten resume that the original does not contain.
//
// The AI is told not to invent anything, but it can't be trusted to check itself, so this is plain code.
// It looks for new numbers and dates, names (employers, tools, schools), and words that claim seniority or
// a qualification. It can't catch an invented claim made only of ordinary words, such as "led the team",
// and it can flag a harmless rewording. That is why its findings go to the user to confirm.
@Component
public class ClaimChecker {

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}][\\p{L}\\p{N}+#]*(?:[.'’&/-][\\p{L}\\p{N}][\\p{L}\\p{N}+#]*)*");
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:[.,]\\d+)*");
    private static final Pattern BULLET = Pattern.compile("^\\s*[-*•·–▪]\\s*");

    private static final Set<String> HEADINGS = Set.of(
            "summary", "professional summary", "profile", "objective", "career objective", "about", "about me",
            "experience", "work experience", "professional experience", "relevant experience", "employment", "employment history",
            "education", "skills", "technical skills", "core skills", "key skills", "core competencies", "technologies",
            "projects", "personal projects", "certifications", "awards", "achievements", "publications", "languages",
            "volunteer experience", "interests", "references", "contact", "contact information", "additional information");

    // Always checked, however they are written, because each one claims a level or a qualification.
    private static final Set<String> QUALIFICATIONS = Set.of(
            "bachelor", "bachelors", "bachelor's", "master's", "masters", "phd", "mba", "doctorate", "degree", "diploma",
            "certified", "certification", "licensed", "senior", "principal", "director", "manager", "executive",
            "clearance", "fluent", "expert");

    public List<String> findUnsupported(String original, String rewritten, String jobDescription) {
        Set<String> known = words(original);
        Set<String> knownNumbers = numbers(original);
        Set<String> jobNames = namesIn(jobDescription);
        Set<String> unsupported = new LinkedHashSet<>();

        for (String rawLine : rewritten.lines().toList()) {
            boolean bullet = BULLET.matcher(rawLine).find();
            String line = BULLET.matcher(rawLine).replaceFirst("").replaceAll("[*_`]|^#+\\s*", "").trim();
            if (HEADINGS.contains(line.replaceAll(":$", "").trim().toLowerCase(Locale.ROOT))) {
                continue;
            }
            for (String number : numbers(line)) {
                if (!knownNumbers.contains(number)) {
                    unsupported.add(number);
                }
            }
            // Short lines that aren't bullets hold employers, titles and schools, so their first word counts too.
            boolean titleLine = !bullet && !line.endsWith(".") && line.split("\\s+").length <= 10;
            Matcher matcher = WORD.matcher(line);
            while (matcher.find()) {
                String word = matcher.group();
                if (isNumber(word) || isKnown(word, known)) {
                    continue;
                }
                boolean startsSentence = !titleLine && startsSentence(line, matcher.start());
                if (QUALIFICATIONS.contains(key(word)) || jobNames.contains(key(word)) || looksLikeName(word, startsSentence)) {
                    unsupported.add(word);
                }
            }
        }
        return new ArrayList<>(unsupported);
    }

    private static Set<String> words(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            String word = key(matcher.group());
            found.add(word);
            // "CI/CD" also supports "CI", and "Node.js" also supports "Node"
            found.addAll(List.of(word.split("[.'&/-]")));
        }
        return found;
    }

    private static Set<String> namesIn(String text) {
        Set<String> names = new LinkedHashSet<>();
        for (String line : text.lines().toList()) {
            Matcher matcher = WORD.matcher(line);
            while (matcher.find()) {
                if (!isNumber(matcher.group()) && looksLikeName(matcher.group(), startsSentence(line, matcher.start()))) {
                    names.add(key(matcher.group()));
                }
            }
        }
        return names;
    }

    private static boolean isKnown(String word, Set<String> known) {
        String key = key(word);
        if (known.contains(key)) {
            return true;
        }
        // singular and plural count as the same word
        if (known.contains(key + "s") || (key.endsWith("s") && known.contains(key.substring(0, key.length() - 1)))) {
            return true;
        }
        String[] parts = key.split("[.'&/-]");
        return parts.length > 1 && List.of(parts).stream().allMatch(known::contains);
    }

    private static boolean looksLikeName(String word, boolean startsSentence) {
        // A capital or digit after the first letter (AWS, JavaScript, S3) marks a name anywhere.
        if (word.chars().skip(1).anyMatch(c -> Character.isUpperCase(c) || Character.isDigit(c))) {
            return true;
        }
        return Character.isUpperCase(word.charAt(0)) && word.length() > 1 && !startsSentence;
    }

    private static boolean startsSentence(String line, int start) {
        String before = BULLET.matcher(line.substring(0, start)).replaceFirst("").stripTrailing();
        return before.isEmpty() || before.matches(".*[.!?:;•|]$");
    }

    private static Set<String> numbers(String text) {
        Set<String> found = new LinkedHashSet<>();
        Matcher matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group().replace(",", ""));
        }
        return found;
    }

    private static boolean isNumber(String word) {
        return Character.isDigit(word.charAt(0));
    }

    private static String key(String word) {
        return word.toLowerCase(Locale.ROOT).replace('’', '\'');
    }
}
