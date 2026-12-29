package app.folio;

import static java.lang.Math.*;

/** Immutable great-circle segments. Times are supplied by a monotonic clock. */
final class Route {
    private static final double EARTH = 6371000;
    final double[] lat, lon;
    private final double[] starts, bearings;
    final double length, speed;
    final boolean loop;

    Route(double[] lat, double[] lon, double kmh, boolean loop) {
        int n = lat.length;
        if (n < 1 || n > 500 || n != lon.length || !Double.isFinite(kmh) || kmh < 1 || kmh > 300)
            throw new IllegalArgumentException("Check the route and speed.");
        for (int i = 0; i < n; i++) {
            if (!(abs(lat[i]) <= 90 && abs(lon[i]) <= 180))
                throw new IllegalArgumentException("Invalid coordinates.");
        }
        this.lat = lat.clone();
        this.lon = lon.clone();
        this.speed = kmh / 3.6;
        this.loop = loop && n > 1;
        int count = this.loop ? n : n - 1;
        starts = new double[count + 1];
        bearings = new double[count];
        for (int i = 0; i < count; i++) {
            int j = (i + 1) % n;
            double a = toRadians(lat[i]), b = toRadians(lat[j]), dl = toRadians(lon[j] - lon[i]);
            double h = pow(sin((b - a) / 2), 2) + cos(a) * cos(b) * pow(sin(dl / 2), 2);
            starts[i + 1] = starts[i] + 2 * EARTH * asin(sqrt(min(1, max(0,h))));
            bearings[i] = atan2(sin(dl) * cos(b), cos(a) * sin(b) - sin(a) * cos(b) * cos(dl));
        }
        length = starts[count];
        if (n > 1 && length < 0.5) throw new IllegalArgumentException("Move the points farther apart.");
    }

    Fix at(long millis) {
        double d = max(0, millis) / 1000.0 * speed;
        if (loop) d %= length;
        int last = lat.length - 1;
        if (d >= length) return new Fix(lat[last], lon[last], 0, 1, true);
        int i = 0;
        while (i + 1 < bearings.length && d >= starts[i + 1]) i++;
        double a = toRadians(lat[i]), delta = (d - starts[i]) / EARTH, az = bearings[i];
        double b = asin(max(-1, min(1, sin(a) * cos(delta) + cos(a) * sin(delta) * cos(az))));
        double dl = atan2(sin(az) * sin(delta) * cos(a), cos(delta) - sin(a) * sin(b));
        return new Fix(toDegrees(b), (lon[i] + toDegrees(dl) + 540) % 360 - 180,
                (float)((toDegrees(az) + 360) % 360), d / length, false);
    }

    static final class Fix {
        final double lat, lon, progress;
        final float bearing;
        final boolean arrived;

        Fix(double lat, double lon, float bearing, double progress, boolean arrived) {
            this.lat = lat;
            this.lon = lon;
            this.progress = progress;
            this.bearing = bearing;
            this.arrived = arrived;
        }
    }
}
