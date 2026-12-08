package com.transfermarkt.ui;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

@Component("ui")
public class UiVisualHelper {

    private record ClubTheme(String primary, String secondary, String monogram, String pattern) {}

    private static final Map<String, ClubTheme> CLUB_THEMES = new HashMap<>();
    private static final Map<String, String> FLAG_CODES = new HashMap<>();

    private static final ClubTheme[] FALLBACK_THEMES = new ClubTheme[]{
            new ClubTheme("#1d4ed8", "#ffffff", "", "stripes"),
            new ClubTheme("#b91c1c", "#facc15", "", "halves"),
            new ClubTheme("#047857", "#ffffff", "", "sash"),
            new ClubTheme("#4338ca", "#38bdf8", "", "chevron"),
            new ClubTheme("#0f172a", "#f59e0b", "", "stripes"),
            new ClubTheme("#9f1239", "#fde68a", "", "halves"),
            new ClubTheme("#0369a1", "#e0f2fe", "", "sash"),
            new ClubTheme("#6d28d9", "#ffffff", "", "chevron")
    };

    static {
        // Turkey
        registerClub("galatasaray",        "#A90432", "#FDB912", "GS",  "halves");
        registerClub("fenerbahce",         "#002D72", "#FFED00", "FB",  "stripes");
        registerClub("besiktas",           "#111111", "#E5E7EB", "BJK", "stripes");
        registerClub("trabzonspor",        "#81122E", "#3BB0E6", "TS",  "stripes");
        registerClub("basaksehir",         "#F36F21", "#1B2A4A", "IBF", "halves");

        // Spain
        registerClub("real madrid",        "#FFFFFF", "#FEBE10", "RMA", "sash");
        registerClub("barcelona",          "#A50044", "#004D98", "FCB", "stripes");
        registerClub("atletico madrid",    "#CB3524", "#272E61", "ATM", "stripes");
        registerClub("athletic bilbao",    "#EE2523", "#FFFFFF", "ATH", "stripes");
        registerClub("real sociedad",      "#0067B1", "#FFFFFF", "RSO", "stripes");
        registerClub("villarreal",         "#FFE667", "#005187", "VIL", "chevron");

        // England
        registerClub("manchester city",    "#6CABDD", "#1C2C5B", "MCI", "sash");
        registerClub("arsenal",            "#EF0107", "#FFFFFF", "ARS", "halves");
        registerClub("liverpool",          "#C8102E", "#00B2A9", "LIV", "chevron");
        registerClub("chelsea",            "#034694", "#FFFFFF", "CHE", "chevron");
        registerClub("manchester united",  "#DA291C", "#FBE122", "MUN", "halves");
        registerClub("tottenham",          "#132257", "#FFFFFF", "TOT", "sash");
        registerClub("newcastle",          "#111111", "#FFFFFF", "NEW", "stripes");
        registerClub("aston villa",        "#670E36", "#95BFE5", "AVL", "halves");

        // Germany
        registerClub("bayern munich",      "#DC052D", "#0066B2", "BAY", "chevron");
        registerClub("borussia dortmund",  "#FDE100", "#111111", "BVB", "halves");
        registerClub("bayer leverkusen",   "#E32221", "#111111", "B04", "sash");
        registerClub("rb leipzig",         "#DD0741", "#FFFFFF", "RBL", "chevron");
        registerClub("eintracht frankfurt","#E1000F", "#111111", "SGE", "stripes");

        // Italy
        registerClub("inter",              "#010E80", "#111111", "INT", "stripes");
        registerClub("ac milan",           "#FB090B", "#111111", "ACM", "stripes");
        registerClub("juventus",           "#111111", "#FFFFFF", "JUV", "stripes");
        registerClub("napoli",             "#12A0D7", "#003C82", "NAP", "chevron");
        registerClub("roma",               "#8E1F2F", "#F0BC42", "ASR", "sash");
        registerClub("atalanta",           "#1E71B8", "#111111", "ATA", "stripes");

        // France
        registerClub("paris saint-germain","#004170", "#DA291C", "PSG", "stripes");
        registerClub("psg",                "#004170", "#DA291C", "PSG", "stripes");
        registerClub("marseille",          "#2FAEE0", "#FFFFFF", "OM",  "sash");
        registerClub("monaco",             "#E51B22", "#FFFFFF", "ASM", "sash");
        registerClub("lyonnais",           "#0E4094", "#DA291C", "OL",  "chevron");

        // Netherlands & Portugal
        registerClub("ajax",               "#D2122E", "#FFFFFF", "AJX", "stripes");
        registerClub("psv",                "#ED1C24", "#FFFFFF", "PSV", "stripes");
        registerClub("feyenoord",          "#E30613", "#111111", "FEY", "halves");
        registerClub("benfica",            "#E83030", "#FFFFFF", "SLB", "chevron");
        registerClub("porto",              "#00428C", "#FFFFFF", "FCP", "stripes");
        registerClub("sporting",           "#008057", "#FFFFFF", "SCP", "stripes");

        // Flags (60+ football countries/nationalities)
        FLAG_CODES.put("turkey", "tr");
        FLAG_CODES.put("turkiye", "tr");
        FLAG_CODES.put("spain", "es");
        FLAG_CODES.put("england", "gb-eng");
        FLAG_CODES.put("scotland", "gb-sct");
        FLAG_CODES.put("wales", "gb-wls");
        FLAG_CODES.put("northern ireland", "gb-nir");
        FLAG_CODES.put("united kingdom", "gb");
        FLAG_CODES.put("france", "fr");
        FLAG_CODES.put("germany", "de");
        FLAG_CODES.put("italy", "it");
        FLAG_CODES.put("portugal", "pt");
        FLAG_CODES.put("netherlands", "nl");
        FLAG_CODES.put("holland", "nl");
        FLAG_CODES.put("belgium", "be");
        FLAG_CODES.put("brazil", "br");
        FLAG_CODES.put("argentina", "ar");
        FLAG_CODES.put("uruguay", "uy");
        FLAG_CODES.put("colombia", "co");
        FLAG_CODES.put("chile", "cl");
        FLAG_CODES.put("ecuador", "ec");
        FLAG_CODES.put("peru", "pe");
        FLAG_CODES.put("paraguay", "py");
        FLAG_CODES.put("venezuela", "ve");
        FLAG_CODES.put("mexico", "mx");
        FLAG_CODES.put("usa", "us");
        FLAG_CODES.put("united states", "us");
        FLAG_CODES.put("canada", "ca");
        FLAG_CODES.put("croatia", "hr");
        FLAG_CODES.put("serbia", "rs");
        FLAG_CODES.put("slovenia", "si");
        FLAG_CODES.put("bosnia", "ba");
        FLAG_CODES.put("bosnia and herzegovina", "ba");
        FLAG_CODES.put("montenegro", "me");
        FLAG_CODES.put("albania", "al");
        FLAG_CODES.put("north macedonia", "mk");
        FLAG_CODES.put("kosovo", "xk");
        FLAG_CODES.put("poland", "pl");
        FLAG_CODES.put("switzerland", "ch");
        FLAG_CODES.put("austria", "at");
        FLAG_CODES.put("czech republic", "cz");
        FLAG_CODES.put("czechia", "cz");
        FLAG_CODES.put("slovakia", "sk");
        FLAG_CODES.put("hungary", "hu");
        FLAG_CODES.put("romania", "ro");
        FLAG_CODES.put("bulgaria", "bg");
        FLAG_CODES.put("greece", "gr");
        FLAG_CODES.put("ukraine", "ua");
        FLAG_CODES.put("georgia", "ge");
        FLAG_CODES.put("norway", "no");
        FLAG_CODES.put("sweden", "se");
        FLAG_CODES.put("denmark", "dk");
        FLAG_CODES.put("finland", "fi");
        FLAG_CODES.put("iceland", "is");
        FLAG_CODES.put("ireland", "ie");
        FLAG_CODES.put("republic of ireland", "ie");
        FLAG_CODES.put("morocco", "ma");
        FLAG_CODES.put("nigeria", "ng");
        FLAG_CODES.put("senegal", "sn");
        FLAG_CODES.put("ghana", "gh");
        FLAG_CODES.put("cameroon", "cm");
        FLAG_CODES.put("ivory coast", "ci");
        FLAG_CODES.put("cote d'ivoire", "ci");
        FLAG_CODES.put("egypt", "eg");
        FLAG_CODES.put("algeria", "dz");
        FLAG_CODES.put("tunisia", "tn");
        FLAG_CODES.put("mali", "ml");
        FLAG_CODES.put("japan", "jp");
        FLAG_CODES.put("south korea", "kr");
        FLAG_CODES.put("korea republic", "kr");
        FLAG_CODES.put("australia", "au");
        FLAG_CODES.put("iran", "ir");
        FLAG_CODES.put("saudi arabia", "sa");
    }

    private static void registerClub(String key, String primary, String secondary, String monogram, String pattern) {
        CLUB_THEMES.put(key, new ClubTheme(primary, secondary, monogram, pattern));
    }

    private ClubTheme resolveClub(String clubName) {
        if (clubName == null || clubName.isBlank()
                || "free agent".equalsIgnoreCase(clubName.trim())
                || "-".equals(clubName.trim())) {
            return new ClubTheme("#475569", "#94a3b8", "FA", "solid");
        }
        String norm = normalizeAscii(clubName).toLowerCase(Locale.ROOT);
        for (Map.Entry<String, ClubTheme> entry : CLUB_THEMES.entrySet()) {
            if (norm.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        int idx = Math.abs(norm.hashCode()) % FALLBACK_THEMES.length;
        ClubTheme base = FALLBACK_THEMES[idx];
        return new ClubTheme(base.primary(), base.secondary(), deriveMonogram(clubName), base.pattern());
    }

    public String clubPrimary(String clubName) {
        return resolveClub(clubName).primary();
    }

    public String clubSecondary(String clubName) {
        return resolveClub(clubName).secondary();
    }

    public String clubPattern(String clubName) {
        return resolveClub(clubName).pattern();
    }

    public String clubMonogram(String clubName) {
        String mono = resolveClub(clubName).monogram();
        return (mono != null && !mono.isBlank()) ? mono : deriveMonogram(clubName);
    }

    public String clubTextColor(String clubName) {
        String hex = clubPrimary(clubName).replace("#", "");
        if (hex.length() != 6) {
            return "#FFFFFF";
        }
        try {
            int r = Integer.parseInt(hex.substring(0, 2), 16);
            int g = Integer.parseInt(hex.substring(2, 4), 16);
            int b = Integer.parseInt(hex.substring(4, 6), 16);
            double luminance = (0.299 * r + 0.587 * g + 0.114 * b);
            return luminance > 175 ? "#0F172A" : "#FFFFFF";
        } catch (NumberFormatException ex) {
            return "#FFFFFF";
        }
    }

    private String deriveMonogram(String clubName) {
        if (clubName == null || clubName.isBlank()) {
            return "FC";
        }
        String cleaned = normalizeAscii(clubName).replaceAll("[^A-Za-z0-9 ]", " ").trim();
        if (cleaned.isEmpty()) {
            return "FC";
        }
        String[] parts = cleaned.split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(3, parts[0].length())).toUpperCase(Locale.ROOT);
        }
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty() && sb.length() < 3) {
                sb.append(Character.toUpperCase(p.charAt(0)));
            }
        }
        return sb.toString();
    }

    public String flagCode(String countryOrNationality) {
        if (countryOrNationality == null || countryOrNationality.isBlank()) {
            return null;
        }
        String key = normalizeAscii(countryOrNationality).toLowerCase(Locale.ROOT).trim();
        return FLAG_CODES.get(key);
    }

    public String initials(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "PL";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            String p = parts[0];
            return p.substring(0, Math.min(2, p.length())).toUpperCase(Locale.ROOT);
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
    }

    public String positionShort(String position) {
        if (position == null || position.isBlank()) {
            return "—";
        }
        return switch (position.trim().toLowerCase(Locale.ROOT)) {
            case "goalkeeper" -> "GK";
            case "centre-back", "center-back" -> "CB";
            case "left-back" -> "LB";
            case "right-back" -> "RB";
            case "defensive midfield", "defensive midfielder" -> "DM";
            case "central midfield", "central midfielder" -> "CM";
            case "attacking midfield", "attacking midfielder" -> "AM";
            case "left winger" -> "LW";
            case "right winger" -> "RW";
            case "centre-forward", "center-forward", "striker" -> "CF";
            default -> position.substring(0, Math.min(3, position.length())).toUpperCase(Locale.ROOT);
        };
    }

    public String positionBadgeClass(String position) {
        if (position == null || position.isBlank()) {
            return "pos-mid";
        }
        String p = position.trim().toLowerCase(Locale.ROOT);
        if (p.contains("goalkeeper") || p.equals("gk")) {
            return "pos-gk";
        }
        if (p.contains("back") || p.contains("defend")) {
            return "pos-def";
        }
        if (p.contains("midfield")) {
            return "pos-mid";
        }
        return "pos-fwd";
    }

    public String ratingBadgeClass(BigDecimal rating) {
        if (rating == null) {
            return "rating-none";
        }
        if (rating.compareTo(BigDecimal.valueOf(7.5)) >= 0) {
            return "rating-high";
        }
        if (rating.compareTo(BigDecimal.valueOf(6.5)) >= 0) {
            return "rating-mid";
        }
        return "rating-low";
    }

    public String statusDotClass(String availabilityStatus) {
        if (availabilityStatus == null) {
            return "dot-neutral";
        }
        return switch (availabilityStatus.trim().toLowerCase(Locale.ROOT)) {
            case "fit" -> "dot-fit";
            case "injured" -> "dot-injured";
            case "suspended" -> "dot-suspended";
            default -> "dot-neutral";
        };
    }

    public String formatMarketValue(BigDecimal value) {
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            return "€0";
        }
        BigDecimal billion = BigDecimal.valueOf(1_000_000_000L);
        BigDecimal million = BigDecimal.valueOf(1_000_000L);
        BigDecimal thousand = BigDecimal.valueOf(1_000L);
        if (value.compareTo(billion) >= 0) {
            BigDecimal b = value.divide(billion, 2, RoundingMode.HALF_UP);
            return "€" + b.toPlainString() + "bn";
        }
        if (value.compareTo(million) >= 0) {
            BigDecimal m = value.divide(million, 2, RoundingMode.HALF_UP);
            return "€" + m.toPlainString() + "m";
        }
        if (value.compareTo(thousand) >= 0) {
            BigDecimal k = value.divide(thousand, 0, RoundingMode.HALF_UP);
            return "€" + k.toPlainString() + "k";
        }
        return "€" + value.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    public String slug(String name) {
        if (name == null || name.isBlank()) {
            return "unknown";
        }
        String ascii = normalizeAscii(name).toLowerCase(Locale.ROOT);
        String slug = ascii.replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "unknown" : slug;
    }

    private String normalizeAscii(String input) {
        if (input == null) {
            return "";
        }
        String replaced = input
                .replace('ı', 'i').replace('İ', 'I')
                .replace('ş', 's').replace('Ş', 'S')
                .replace('ğ', 'g').replace('Ğ', 'G')
                .replace('ü', 'u').replace('Ü', 'U')
                .replace('ö', 'o').replace('Ö', 'O')
                .replace('ç', 'c').replace('Ç', 'C')
                .replace('ø', 'o').replace('Ø', 'O');
        return Normalizer.normalize(replaced, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }
}
