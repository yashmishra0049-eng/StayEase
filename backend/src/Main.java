import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class Main {
  static final String URL = System.getenv().getOrDefault(
      "DB_URL",
      "jdbc:mysql://localhost:3306/stayease?useSSL=false&allowPublicKeyRetrieval=true"
  );
  static final String USER = System.getenv("DB_USER");
  static final String PASS = System.getenv("DB_PASS");

  static {
    if (USER == null || USER.isBlank() || PASS == null || PASS.isBlank()) {
      throw new IllegalStateException(
          "Please set DB_USER and DB_PASS environment variables before starting StayEase."
      );
    }
  }
  static final Map<String, Integer> sessions = new ConcurrentHashMap<>();   // token -> user id


  static String esc(String s) {
    return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "").replace("\t", " ");
  }

  static String json(ResultSet rs) throws SQLException {
    ResultSetMetaData m = rs.getMetaData();
    StringBuilder sb = new StringBuilder("[");
    boolean first = true;
    while (rs.next()) {
      if (!first) sb.append(',');
      first = false;
      sb.append('{');
      for (int i = 1; i <= m.getColumnCount(); i++) {
        if (i > 1) sb.append(',');
        Object v = rs.getObject(i);
        sb.append('"').append(m.getColumnLabel(i)).append("\":");
        if (v == null) sb.append("null");
        else if (v instanceof Number) sb.append(v);
        else sb.append('"').append(esc(v.toString())).append('"');
      }
      sb.append('}');
    }
    return sb.append(']').toString();
  }

  static String one(ResultSet rs) throws SQLException {          // first row as object
    String a = json(rs);
    return a.length() <= 2 ? "{}" : a.substring(1, a.length() - 1);
  }

  static Map<String, String> parse(String s) {
    Map<String, String> m = new HashMap<>();
    if (s == null || s.isEmpty()) return m;
    for (String kv : s.split("&")) {
      String[] p = kv.split("=", 2);
      m.put(URLDecoder.decode(p[0], StandardCharsets.UTF_8),
            p.length > 1 ? URLDecoder.decode(p[1], StandardCharsets.UTF_8).trim() : "");
    }
    return m;
  }

  static void need(Map<String, String> f, String... keys) {
    for (String k : keys)
      if (f.get(k) == null || f.get(k).isEmpty()) throw new IllegalArgumentException(k + " is required");
  }

  static void send(HttpExchange ex, int code, String body) throws IOException { send(ex, code, body, "application/json"); }

  static void send(HttpExchange ex, int code, String body, String type) throws IOException {
    byte[] b = body.getBytes(StandardCharsets.UTF_8);
    ex.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
    ex.sendResponseHeaders(code, b.length);
    ex.getResponseBody().write(b);
    ex.close();
  }

  static void serveFile(HttpExchange ex, String path) throws IOException {
    if (path.equals("/")) path = "/index.html";
    Path p = Paths.get("frontend", path).normalize();
    if (!p.startsWith("frontend") || !Files.isRegularFile(p)) { send(ex, 404, "Not found", "text/plain"); return; }
    String t = path.endsWith(".css") ? "text/css" : path.endsWith(".js") ? "application/javascript" : "text/html";
    byte[] b = Files.readAllBytes(p);
    ex.getResponseHeaders().set("Content-Type", t + "; charset=utf-8");
    ex.sendResponseHeaders(200, b.length);
    ex.getResponseBody().write(b);
    ex.close();
  }

  // ---------- PRICING ENGINE ----------
  // returns {nights, base, weekendExtra, longStayDiscount, couponDiscount, total}
  static long[] price(Connection c, int pid, LocalDate in, LocalDate out, String coupon) throws SQLException {
    PreparedStatement ps = c.prepareStatement("SELECT price_per_night FROM properties WHERE id=?");
    ps.setInt(1, pid);
    ResultSet rs = ps.executeQuery();
    if (!rs.next()) throw new IllegalArgumentException("Property not found");
    double rate = rs.getDouble(1);
    long nights = ChronoUnit.DAYS.between(in, out);
    if (nights < 1 || nights > 30) throw new IllegalArgumentException("Stay must be between 1 and 30 nights");
    if (in.isBefore(LocalDate.now())) throw new IllegalArgumentException("Check-in cannot be in the past");

    double base = 0, weekend = 0;
    for (LocalDate d = in; d.isBefore(out); d = d.plusDays(1)) {
      base += rate;
      if (d.getDayOfWeek() == DayOfWeek.FRIDAY || d.getDayOfWeek() == DayOfWeek.SATURDAY) weekend += rate * 0.20; // weekend surge
    }
    double sub = base + weekend;
    double longDisc = nights >= 7 ? sub * 0.10 : 0;                                  // long-stay discount
    double cp = 0;
    if (coupon != null && !coupon.isEmpty()) {
      PreparedStatement cs = c.prepareStatement("SELECT percent FROM coupons WHERE code=? AND active=1");
      cs.setString(1, coupon.toUpperCase());
      ResultSet cr = cs.executeQuery();
      if (!cr.next()) throw new IllegalArgumentException("Invalid coupon code");
      cp = (sub - longDisc) * cr.getInt(1) / 100.0;
    }
    long b = Math.round(base), w = Math.round(weekend), l = Math.round(longDisc), k = Math.round(cp);
    return new long[]{nights, b, w, l, k, b + w - l - k};
  }

  static String quote(long[] p) {
    return "{\"nights\":" + p[0] + ",\"base\":" + p[1] + ",\"weekend\":" + p[2] + ",\"long_stay\":" + p[3]
         + ",\"coupon\":" + p[4] + ",\"total\":" + p[5] + "}";
  }

  static boolean overlaps(Connection c, int pid, LocalDate in, LocalDate out) throws SQLException {
    PreparedStatement ps = c.prepareStatement(
      "SELECT COUNT(*) FROM bookings WHERE property_id=? AND status='Confirmed' AND check_in<? AND check_out>?");
    ps.setInt(1, pid); ps.setDate(2, java.sql.Date.valueOf(out)); ps.setDate(3, java.sql.Date.valueOf(in));
    ResultSet rs = ps.executeQuery(); rs.next();
    return rs.getInt(1) > 0;
  }

  static String roleOf(Connection c, int uid) throws SQLException {
    PreparedStatement ps = c.prepareStatement("SELECT role FROM users WHERE id=?");
    ps.setInt(1, uid);
    ResultSet rs = ps.executeQuery();
    return rs.next() ? rs.getString(1) : "";
  }

  // ---------- ROUTES ----------
  static String route(Connection c, String m, String path, Map<String, String> q, Map<String, String> f, int uid) throws Exception {
    String r = m + " " + path;
    String[] s = path.split("/");

    if (r.equals("POST /api/register")) {
      need(f, "name", "email", "password", "role");
      if (!f.get("email").matches("^[^@\\s]+@[^@\\s]+\\.[a-zA-Z]{2,}$")) throw new IllegalArgumentException("Invalid email");
      if (f.get("password").length() < 6) throw new IllegalArgumentException("Password must be at least 6 characters");
      if (!List.of("guest", "host").contains(f.get("role"))) throw new IllegalArgumentException("Invalid role");
      PreparedStatement chk = c.prepareStatement("SELECT id FROM users WHERE email=?");
      chk.setString(1, f.get("email").toLowerCase());
      if (chk.executeQuery().next()) throw new IllegalArgumentException("Email already registered");
      PreparedStatement ps = c.prepareStatement("INSERT INTO users(name,email,password_hash,role) VALUES(?,?,SHA2(?,256),?)");
      ps.setString(1, f.get("name")); ps.setString(2, f.get("email").toLowerCase());
      ps.setString(3, f.get("password")); ps.setString(4, f.get("role"));
      ps.executeUpdate();
      return "{\"registered\":true}";
    }
    if (r.equals("POST /api/login")) {
      need(f, "email", "password");
      PreparedStatement ps = c.prepareStatement("SELECT id,name,role FROM users WHERE email=? AND password_hash=SHA2(?,256)");
      ps.setString(1, f.get("email").toLowerCase()); ps.setString(2, f.get("password"));
      ResultSet rs = ps.executeQuery();
      if (!rs.next()) throw new IllegalArgumentException("Wrong email or password");
      String t = UUID.randomUUID().toString();
      sessions.put(t, rs.getInt(1));
      return "{\"token\":\"" + t + "\",\"name\":\"" + esc(rs.getString(2)) + "\",\"role\":\"" + rs.getString(3) + "\"}";
    }

    if (r.equals("GET /api/properties")) {
      String from = q.getOrDefault("from", ""), to = q.getOrDefault("to", "");
      boolean dates = !from.isEmpty() && !to.isEmpty();
      String type = q.getOrDefault("type", "");
      String sort = switch (q.getOrDefault("sort", "")) {
        case "price_asc" -> "p.price_per_night ASC";
        case "price_desc" -> "p.price_per_night DESC";
        default -> "rating DESC, p.id DESC";
      };
      PreparedStatement ps = c.prepareStatement(
        "SELECT p.id,p.title,p.city,p.type,p.price_per_night,p.max_guests,p.amenities," +
        "COALESCE(ROUND(AVG(r.rating),1),0) AS rating, COUNT(r.id) AS reviews " +
        "FROM properties p LEFT JOIN reviews r ON r.property_id=p.id " +
        "WHERE p.city LIKE ? AND (?='' OR p.type=?) AND p.max_guests>=? AND p.price_per_night<=? " +
        "AND (?='' OR NOT EXISTS (SELECT 1 FROM bookings b WHERE b.property_id=p.id AND b.status='Confirmed' " +
        "AND b.check_in<? AND b.check_out>?)) GROUP BY p.id ORDER BY " + sort);
      ps.setString(1, "%" + q.getOrDefault("city", "") + "%");
      ps.setString(2, type); ps.setString(3, type);
      ps.setInt(4, Integer.parseInt(q.getOrDefault("guests", "1")));
      ps.setInt(5, Integer.parseInt(q.getOrDefault("max", "1000000")));
      ps.setString(6, dates ? "x" : "");
      ps.setString(7, dates ? to : "1000-01-01"); ps.setString(8, dates ? from : "1000-01-01");
      return json(ps.executeQuery());
    }
    if (m.equals("GET") && path.startsWith("/api/properties/")) {
      int id = Integer.parseInt(s[3]);
      PreparedStatement p = c.prepareStatement(
        "SELECT p.*, u.name AS host_name, COALESCE(ROUND(AVG(r.rating),1),0) AS rating, COUNT(r.id) AS reviews " +
        "FROM properties p JOIN users u ON u.id=p.host_id LEFT JOIN reviews r ON r.property_id=p.id WHERE p.id=? GROUP BY p.id,u.name");
      p.setInt(1, id);
      String prop = one(p.executeQuery());
      if (prop.equals("{}")) throw new IllegalArgumentException("Property not found");
      PreparedStatement rv = c.prepareStatement(
        "SELECT r.rating,r.comment,r.created_at,u.name FROM reviews r JOIN users u ON u.id=r.guest_id WHERE r.property_id=? ORDER BY r.id DESC");
      rv.setInt(1, id);
      PreparedStatement bk = c.prepareStatement(
        "SELECT check_in,check_out FROM bookings WHERE property_id=? AND status='Confirmed' AND check_out>=CURDATE() ORDER BY check_in");
      bk.setInt(1, id);
      return "{\"property\":" + prop + ",\"reviews\":" + json(rv.executeQuery()) + ",\"booked\":" + json(bk.executeQuery()) + "}";
    }
    if (r.equals("POST /api/quote")) {
      need(f, "property_id", "from", "to");
      return quote(price(c, Integer.parseInt(f.get("property_id")), LocalDate.parse(f.get("from")), LocalDate.parse(f.get("to")), f.get("coupon")));
    }

    // ---- everything below needs login ----
    if (uid == 0) return "401";

    if (r.equals("POST /api/bookings")) {
      need(f, "property_id", "from", "to", "guests");
      int pid = Integer.parseInt(f.get("property_id")), guests = Integer.parseInt(f.get("guests"));
      LocalDate in = LocalDate.parse(f.get("from")), out = LocalDate.parse(f.get("to"));
      c.setAutoCommit(false);
      try {
        PreparedStatement lock = c.prepareStatement("SELECT host_id,max_guests FROM properties WHERE id=? FOR UPDATE"); // row lock
        lock.setInt(1, pid);
        ResultSet lr = lock.executeQuery();
        if (!lr.next()) throw new IllegalArgumentException("Property not found");
        if (lr.getInt(1) == uid) throw new IllegalArgumentException("You cannot book your own property");
        if (guests < 1 || guests > lr.getInt(2)) throw new IllegalArgumentException("Maximum guests allowed: " + lr.getInt(2));
        if (overlaps(c, pid, in, out)) throw new IllegalStateException("Sorry, these dates are already booked");
        long[] p = price(c, pid, in, out, f.get("coupon"));
        PreparedStatement ins = c.prepareStatement(
          "INSERT INTO bookings(property_id,guest_id,check_in,check_out,guests,total_price,coupon) VALUES(?,?,?,?,?,?,?)",
          Statement.RETURN_GENERATED_KEYS);
        ins.setInt(1, pid); ins.setInt(2, uid); ins.setDate(3, java.sql.Date.valueOf(in)); ins.setDate(4, java.sql.Date.valueOf(out));
        ins.setInt(5, guests); ins.setLong(6, p[5]);
        String cp = f.getOrDefault("coupon", "");
        ins.setString(7, cp.isEmpty() ? null : cp.toUpperCase());
        ins.executeUpdate();
        ResultSet k = ins.getGeneratedKeys(); k.next();
        c.commit();
        return "{\"booking_id\":" + k.getInt(1) + ",\"total\":" + p[5] + "}";
      } catch (Exception e) { c.rollback(); throw e; }
    }
    if (r.equals("GET /api/my/bookings")) {
      PreparedStatement ps = c.prepareStatement(
        "SELECT b.*, p.title, p.city, CASE WHEN b.status='Confirmed' AND b.check_out<CURDATE() THEN 'Completed' ELSE b.status END AS state, " +
        "(SELECT COUNT(*) FROM reviews r WHERE r.booking_id=b.id) AS reviewed " +
        "FROM bookings b JOIN properties p ON p.id=b.property_id WHERE b.guest_id=? ORDER BY b.id DESC");
      ps.setInt(1, uid);
      return json(ps.executeQuery());
    }
    if (m.equals("PUT") && path.matches("/api/bookings/\\d+/cancel")) {
      PreparedStatement ps = c.prepareStatement("SELECT guest_id,check_in,total_price,status FROM bookings WHERE id=?");
      ps.setInt(1, Integer.parseInt(s[3]));
      ResultSet rs = ps.executeQuery();
      if (!rs.next() || rs.getInt(1) != uid) return "403";
      if (!rs.getString(4).equals("Confirmed")) throw new IllegalArgumentException("Booking is already cancelled");
      long days = ChronoUnit.DAYS.between(LocalDate.now(), rs.getDate(2).toLocalDate());
      if (days < 0) throw new IllegalArgumentException("Stay has already started, cannot cancel");
      int pct = days >= 7 ? 100 : days >= 2 ? 50 : 0;               // refund policy
      long refund = Math.round(rs.getInt(3) * pct / 100.0);
      PreparedStatement up = c.prepareStatement("UPDATE bookings SET status='Cancelled', refund=? WHERE id=?");
      up.setLong(1, refund); up.setInt(2, Integer.parseInt(s[3]));
      up.executeUpdate();
      return "{\"refund\":" + refund + ",\"percent\":" + pct + "}";
    }
    if (r.equals("POST /api/reviews")) {
      need(f, "booking_id", "rating");
      int rating = Integer.parseInt(f.get("rating"));
      if (rating < 1 || rating > 5) throw new IllegalArgumentException("Rating must be 1 to 5");
      PreparedStatement ps = c.prepareStatement("SELECT guest_id,property_id,check_out,status FROM bookings WHERE id=?");
      ps.setInt(1, Integer.parseInt(f.get("booking_id")));
      ResultSet rs = ps.executeQuery();
      if (!rs.next() || rs.getInt(1) != uid) return "403";
      if (!rs.getString(4).equals("Confirmed") || !rs.getDate(3).toLocalDate().isBefore(LocalDate.now()))
        throw new IllegalArgumentException("You can review only after completing your stay");
      PreparedStatement dup = c.prepareStatement("SELECT id FROM reviews WHERE booking_id=?");
      dup.setInt(1, Integer.parseInt(f.get("booking_id")));
      if (dup.executeQuery().next()) throw new IllegalArgumentException("You already reviewed this stay");
      PreparedStatement ins = c.prepareStatement("INSERT INTO reviews(booking_id,property_id,guest_id,rating,comment) VALUES(?,?,?,?,?)");
      ins.setInt(1, Integer.parseInt(f.get("booking_id"))); ins.setInt(2, rs.getInt(2)); ins.setInt(3, uid);
      ins.setInt(4, rating); ins.setString(5, f.getOrDefault("comment", ""));
      ins.executeUpdate();
      return "{\"saved\":true}";
    }

    // ---- host only ----
    if (path.startsWith("/api/host/") || r.equals("POST /api/properties")) {
      if (!roleOf(c, uid).equals("host")) return "403";
      if (r.equals("POST /api/properties")) {
        need(f, "title", "city", "type", "price", "guests");
        if (!List.of("Room", "Apartment", "Villa", "Hostel").contains(f.get("type"))) throw new IllegalArgumentException("Invalid type");
        int price = Integer.parseInt(f.get("price")), g = Integer.parseInt(f.get("guests"));
        if (price < 100 || g < 1) throw new IllegalArgumentException("Invalid price or guest count");
        PreparedStatement ps = c.prepareStatement(
          "INSERT INTO properties(host_id,title,city,type,price_per_night,max_guests,amenities,description) VALUES(?,?,?,?,?,?,?,?)");
        ps.setInt(1, uid); ps.setString(2, f.get("title")); ps.setString(3, f.get("city")); ps.setString(4, f.get("type"));
        ps.setInt(5, price); ps.setInt(6, g); ps.setString(7, f.getOrDefault("amenities", "")); ps.setString(8, f.getOrDefault("description", ""));
        ps.executeUpdate();
        return "{\"saved\":true}";
      }
      if (r.equals("GET /api/host/properties")) {
        PreparedStatement ps = c.prepareStatement(
          "SELECT p.id,p.title,p.city,p.price_per_night," +
          "(SELECT COUNT(*) FROM bookings b WHERE b.property_id=p.id AND b.status='Confirmed') AS bookings," +
          "COALESCE((SELECT SUM(b.total_price) FROM bookings b WHERE b.property_id=p.id AND b.status='Confirmed'),0) AS revenue " +
          "FROM properties p WHERE p.host_id=? ORDER BY p.id DESC");
        ps.setInt(1, uid);
        return json(ps.executeQuery());
      }
      if (r.equals("GET /api/host/bookings")) {
        PreparedStatement ps = c.prepareStatement(
          "SELECT b.id,p.title,u.name AS guest,b.check_in,b.check_out,b.guests,b.total_price,b.status " +
          "FROM bookings b JOIN properties p ON p.id=b.property_id JOIN users u ON u.id=b.guest_id " +
          "WHERE p.host_id=? ORDER BY b.id DESC");
        ps.setInt(1, uid);
        return json(ps.executeQuery());
      }
    }
    return null;
  }

  // ---------- SERVER ----------
  static void handle(HttpExchange ex) throws IOException {
    String path = ex.getRequestURI().getPath(), method = ex.getRequestMethod();
    if (!path.startsWith("/api/")) { serveFile(ex, path); return; }
    try {
      Map<String, String> q = parse(ex.getRequestURI().getRawQuery());
      Map<String, String> f = parse(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      String token = ex.getRequestHeaders().getFirst("X-Token");
      int uid = token == null ? 0 : sessions.getOrDefault(token, 0);
      try (Connection c = DriverManager.getConnection(URL, USER, PASS)) {
        String r = route(c, method, path, q, f, uid);
        if (r == null) send(ex, 404, "{\"error\":\"Route not found\"}");
        else if (r.equals("401")) send(ex, 401, "{\"error\":\"Please login first\"}");
        else if (r.equals("403")) send(ex, 403, "{\"error\":\"Not allowed\"}");
        else send(ex, method.equals("POST") ? 201 : 200, r);
      }
    } catch (IllegalStateException e) {
      send(ex, 409, "{\"error\":\"" + esc(e.getMessage()) + "\"}");
    } catch (IllegalArgumentException | DateTimeException e) {
      send(ex, 400, "{\"error\":\"" + esc(String.valueOf(e.getMessage())) + "\"}");
    } catch (Exception e) {
      e.printStackTrace();
      send(ex, 500, "{\"error\":\"Server error\"}");
    }
  }

  public static void main(String[] a) throws Exception {
    HttpServer s = HttpServer.create(new InetSocketAddress(8080), 0);
    s.createContext("/", Main::handle);
    s.start();
    System.out.println("StayEase running: http://localhost:8080");
  }
}
