# StayEase – Stay Booking Platform

StayEase is a full-stack stay booking application that allows users to explore available properties and make bookings through a simple and user-friendly interface.

The project is developed using Java, MySQL, HTML, CSS and JavaScript.

## Features

- User registration and login
- Browse available stays and properties
- View property details and pricing
- Search and explore accommodation options
- Book available properties
- Booking management
- Host and guest demo accounts
- Responsive and user-friendly interface
- MySQL database integration

## Technologies Used

| Technology | Purpose |
|---|---|
| Java | Backend development |
| JDBC | Database connectivity |
| MySQL | Database management |
| HTML | Webpage structure |
| CSS | Styling and layout |
| JavaScript | Frontend functionality |

## Project Structure

```text
StayEase/
│
├── backend/
│   ├── lib/
│   ├── src/
│   │   └── Main.java
│   └── out/
│
├── database/
│   └── schema.sql
│
├── frontend/
│   ├── index.html
│   ├── style.css
│   └── app.js
│
├── .gitignore
└── README.md
```

## Requirements

Make sure you have installed:

- Java JDK 17 or above
- MySQL Server
- MySQL Connector/J
- Git (optional)

## Installation and Setup

### 1. Clone the Repository

```bash
git clone https://github.com/yashmishra0049-eng/StayEase.git
```

### 2. Open the Project

Navigate to the project directory:

```bash
cd StayEase
```

### 3. Configure the Database

- Start your MySQL server.
- Open MySQL Workbench or MySQL Command Line.
- Execute the SQL script available at:

```text
database/schema.sql
```

This creates the required database and tables.

### 4. Configure Database Credentials

Set your database connection details using environment variables.

For Windows PowerShell:

```powershell
$env:DB_URL = "jdbc:mysql://localhost:3306/stayease?useSSL=false&allowPublicKeyRetrieval=true"
$env:DB_USER = "root"
$env:DB_PASS = "your_mysql_password"
```

Replace `your_mysql_password` with your local MySQL password.

### 5. Compile and Run the Backend

From the project root directory, execute:

```powershell
javac -cp "backend/lib/*" -d backend/out backend/src/Main.java
```

Then run:

```powershell
java -cp "backend/out;backend/lib/*" Main
```

### 6. Open the Application

Open your browser and visit:

**http://localhost:8080**

The StayEase application should now be accessible locally.

## Demo Accounts

| Role | Email | Password |
|---|---|---|
| Guest | guest@stay.com | guest123 |
| Host | host@stay.com | host123 |

These are demo credentials for testing the application.

## Payment Information

The current version uses a booking flow without an integrated online payment gateway. Razorpay and live payment processing are not yet implemented.

## Future Improvements

- Razorpay payment gateway integration
- UPI, debit card
