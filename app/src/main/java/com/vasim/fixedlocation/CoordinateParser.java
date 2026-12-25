package com.vasim.fixedlocation;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads "lat, lon", degree-minute-second text, or a full Google Maps link. */
final class CoordinateParser {

    private static final String NUM = "([+-]?\\d{1,3}(?:\\.\\d+)?)";
    private static final Pattern PLAIN =
            Pattern.compile("^\\(?\\s*" + NUM + "\\s*[,;\\s]\\s*" + NUM + "\\s*\\)?$");
    // The dropped pin (!3d..!4d..) is more exact than the map centre (@lat,lon).
    private static final Pattern PIN = Pattern.compile("!3d" + NUM + "!4d" + NUM);
    private static final Pattern QUERY = Pattern.compile(
            "[?&](?:q|query|ll|destination)=(?:loc:)?" + NUM + "(?:,|%2C)\\+?" + NUM,
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CENTRE = Pattern.compile("@" + NUM + "," + NUM);
    private static final String DMS_PART =
            "(\\d{1,3})\\s*°\\s*(?:(\\d{1,2})\\s*['′’]\\s*)?(?:(\\d{1,2}(?:\\.\\d+)?)\\s*[\"″”]\\s*)?";
    private static final Pattern DMS = Pattern.compile(
            "^" + DMS_PART + "([NS])[,\\s]*" + DMS_PART + "([EW])$", Pattern.CASE_INSENSITIVE);

    private CoordinateParser() {}

    /** Returns {latitude, longitude}, or null if the text is not a valid position. */
    static double[] parse(String text) {
        if (text == null) return null;
        String s = text.trim();

        Matcher m = PLAIN.matcher(s);
        if (m.find()) return checked(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)));

        m = DMS.matcher(s);
        if (m.find()) {
            double lat = dms(m.group(1), m.group(2), m.group(3));
            double lon = dms(m.group(5), m.group(6), m.group(7));
            if (m.group(4).equalsIgnoreCase("S")) lat = -lat;
            if (m.group(8).equalsIgnoreCase("W")) lon = -lon;
            return checked(lat, lon);
        }

        for (Pattern p : new Pattern[] {PIN, QUERY, CENTRE}) {
            m = p.matcher(s);
            if (m.find()) {
                return checked(Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)));
            }
        }
        return null;
    }

    private static double dms(String d, String m, String s) {
        return Double.parseDouble(d)
                + (m == null ? 0 : Double.parseDouble(m) / 60)
                + (s == null ? 0 : Double.parseDouble(s) / 3600);
    }

    private static double[] checked(double lat, double lon) {
        return Math.abs(lat) <= 90 && Math.abs(lon) <= 180 ? new double[] {lat, lon} : null;
    }
}
