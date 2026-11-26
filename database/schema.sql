CREATE DATABASE IF NOT EXISTS stayease;
USE stayease;

CREATE TABLE IF NOT EXISTS users(
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(80) NOT NULL,
  email VARCHAR(120) UNIQUE NOT NULL,
  password_hash CHAR(64) NOT NULL,
  role ENUM('guest','host') NOT NULL DEFAULT 'guest');

CREATE TABLE IF NOT EXISTS properties(
  id INT AUTO_INCREMENT PRIMARY KEY,
  host_id INT NOT NULL,
  title VARCHAR(120) NOT NULL,
  city VARCHAR(60) NOT NULL,
  type ENUM('Room','Apartment','Villa','Hostel') NOT NULL,
  price_per_night INT NOT NULL,
  max_guests INT NOT NULL,
  amenities VARCHAR(200) DEFAULT '',
  description TEXT,
  FOREIGN KEY(host_id) REFERENCES users(id),
  INDEX(city));

CREATE TABLE IF NOT EXISTS bookings(
  id INT AUTO_INCREMENT PRIMARY KEY,
  property_id INT NOT NULL,
  guest_id INT NOT NULL,
  check_in DATE NOT NULL,
  check_out DATE NOT NULL,
  guests INT NOT NULL,
  total_price INT NOT NULL,
  coupon VARCHAR(20) DEFAULT NULL,
  status ENUM('Confirmed','Cancelled') DEFAULT 'Confirmed',
  refund INT DEFAULT 0,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(property_id) REFERENCES properties(id),
  FOREIGN KEY(guest_id) REFERENCES users(id),
  INDEX(property_id, check_in, check_out));

CREATE TABLE IF NOT EXISTS reviews(
  id INT AUTO_INCREMENT PRIMARY KEY,
  booking_id INT UNIQUE NOT NULL,
  property_id INT NOT NULL,
  guest_id INT NOT NULL,
  rating TINYINT NOT NULL,
  comment VARCHAR(500),
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY(booking_id) REFERENCES bookings(id));

CREATE TABLE IF NOT EXISTS coupons(
  code VARCHAR(20) PRIMARY KEY,
  percent INT NOT NULL,
  active TINYINT DEFAULT 1);

-- Demo data (host@stay.com / host123 , guest@stay.com / guest123)
INSERT INTO users(name,email,password_hash,role) VALUES
('Rohan Mehta','host@stay.com',SHA2('host123',256),'host'),
('Anjali Shah','guest@stay.com',SHA2('guest123',256),'guest');
INSERT INTO properties(host_id,title,city,type,price_per_night,max_guests,amenities,description) VALUES
(1,'Sea-View Studio, Bandra','Mumbai','Apartment',3500,2,'WiFi,AC,Sea View,Kitchen','Bright studio 5 minutes from Bandstand with a full sea view.'),
(1,'Beachside Pool Villa','Goa','Villa',9000,8,'Pool,WiFi,AC,Parking,BBQ','Private villa 2 minutes from Calangute beach. Perfect for groups.'),
(1,'Cozy Mountain Cottage','Manali','Room',2200,3,'Heater,Balcony,Breakfast','Wooden cottage with a valley view and free breakfast.'),
(1,'Backpacker Bunk','Pune','Hostel',600,1,'WiFi,Lockers','Clean dorm bed near Koregaon Park.'),
(1,'Heritage Haveli Room','Jaipur','Room',2800,4,'AC,Breakfast,Courtyard','Stay inside a restored 100 year old haveli.'),
(1,'Lakeside Apartment','Udaipur','Apartment',4200,4,'Lake View,WiFi,Kitchen,AC','Two bedroom apartment overlooking Lake Pichola.');
INSERT INTO coupons(code,percent) VALUES('WELCOME10',10),('SAVE20',20);
INSERT INTO bookings(property_id,guest_id,check_in,check_out,guests,total_price,status) VALUES(1,2,'2026-09-01','2026-09-04',2,10850,'Confirmed');
INSERT INTO reviews(booking_id,property_id,guest_id,rating,comment) VALUES(1,1,2,5,'Amazing view and very clean. Host was helpful!');
