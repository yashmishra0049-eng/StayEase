# StayEase – Stay Booking Platform

StayEase is a full-stack stay-booking web application inspired by platforms such as OYO and Airbnb.

- **Frontend:** HTML, CSS and JavaScript
- **Backend:** Java (JDK built-in HTTP server and JDBC REST API)
- **Database:** MySQL

## Features

- **Transparent pricing:** Displays a price breakdown with base price, weekend surcharge, long-stay discount and coupon discount before booking.
- **Date-based availability:** Search results can exclude properties already booked for the selected dates.
- **Double-booking protection:** Booking uses a database transaction and a row-level lock (`SELECT ... FOR UPDATE`).
- **Verified reviews:** A guest can review a stay only after completing it.
- **Cancellation and refunds:** Refunds are calculated according to the cancellation policy.
- **Host dashboard:** Hosts can view their properties, received bookings and revenue.
- **Guest accounts:** Guests can browse properties, make bookings and view their trips.

## Project structure

```text
StayEase/
├── backend/
│   ├── lib/                 # Place MySQL Connector/J here
│   ├── src/
│   │   └── Main.java
│   └── out/                 # Compiled Java classes (generated)
├── database/
│   └── schema.sql
├── frontend/
│   ├── index.html
│   ├── style.css
│   └── app.js
└── README.md
```

## Requirements

- JDK 17 or later
- MySQL Server
- MySQL Connector/J (JDBC driver)

## Setup and run (Windows PowerShell)

1. **Create the database.** Open MySQL Workbench or the MySQL command line and execute the SQL file:

   ```sql
   SOURCE path/to/StayEase/database/schema.sql;
   ```

   Alternatively, open `database/schema.sql` in MySQL Workbench and execute the script there.

2. **Add the MySQL JDBC driver.** Download MySQL Connector/J from the official MySQL website and place the JAR file inside `backend/lib/`.

3. **Open PowerShell in the project root** (the folder containing `backend`, `database` and `frontend`). Set your own local database credentials. Replace the example password with your actual MySQL password; do not put it in this README or in `Main.java`.

   ```powershell
   $env:DB_URL = "jdbc:mysql://localhost:3306/stayease?useSSL=false&allowPublicKeyRetrieval=true"
   $env:DB_USER = "root"
   $env:DB_PASS = "YOUR_MYSQL_PASSWORD"
   ```

   `DB_USER` should be the MySQL username you use on your computer. If your username is not `root`, enter your own username instead.

4. **Compile the backend:**

   ```powershell
   javac -cp "backend/lib/*" -d backend/out backend/src/Main.java
   ```

5. **Start the server:**

   ```powershell
   java -cp "backend/out;backend/lib/*" Main
   ```

6. Open **http://localhost:8080** in your browser.

> Keep the environment variables and the server in the same PowerShell session. If you close the terminal, set `DB_USER` and `DB_PASS` again before starting the application. These commands set variables only for that terminal session.

## Demo accounts and coupons

If the database schema inserts the sample accounts, use:

- **Guest:** `guest@stay.com` / `guest123`
- **Host:** `host@stay.com` / `host123`

Available sample coupon codes in the project: `WELCOME10` and `SAVE20`.

For a real deployment, change demo credentials and use secure password handling and production-grade configuration.

## API endpoints

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| POST | `/api/register` | Public | Register a guest or host account |
| POST | `/api/login` | Public | Log in and receive a session token |
| GET | `/api/properties?city=&from=&to=&guests=&type=&max=&sort=` | Public | Search properties and check availability |
| GET | `/api/properties/{id}` | Public | Get property details, reviews and booked dates |
| POST | `/api/quote` | Public | Calculate the price breakdown |
| POST | `/api/bookings` | Guest | Create a booking |
| GET | `/api/my/bookings` | Guest | View the guest's bookings |
| PUT | `/api/bookings/{id}/cancel` | Guest | Cancel a booking and calculate the refund |
| POST | `/api/reviews` | Guest | Submit a review after a completed stay |
| POST | `/api/properties` | Host | Add a property listing |
| GET | `/api/host/properties` | Host | View host property and revenue information |
| GET | `/api/host/bookings` | Host | View bookings for the host's properties |

Authenticated API requests use the `X-Token` request header returned by the login endpoint.

## Pricing and cancellation rules

- Friday and Saturday nights have a **20% weekend surcharge**.
- Stays of **7 nights or more** receive a **10% long-stay discount**.
- A valid coupon discount is applied after the long-stay discount.
- Cancellation refund: **100%** when cancelled at least 7 days before check-in, **50%** when cancelled 2–6 days before check-in, and **0%** when cancelled less than 2 days before check-in. A stay that has already started cannot be cancelled.

## Security notes before publishing

- Do not commit your actual MySQL password, `.env` files, or other secrets to GitHub.
- `Main.java` reads database credentials from the `DB_USER` and `DB_PASS` environment variables. It does not contain a default database password.
- Keep your local credentials private. If a real password was ever pushed to a public repository, change that password; deleting it from the latest source file does not remove it from Git history.
- The demo account passwords are sample application credentials, not your MySQL credentials.

## License

Add a license file if you want to specify how others may use, modify or distribute this project.
