-- MySQL dump 10.13  Distrib 8.0.44, for Win64 (x86_64)
--
-- Host: localhost    Database: roms
-- ------------------------------------------------------
-- Server version	8.0.44

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `bill`
--

DROP TABLE IF EXISTS `bill`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `bill` (
  `visit_id` int NOT NULL,
  `subtotal` decimal(10,2) NOT NULL,
  `discount_amount` decimal(10,2) NOT NULL,
  `tax_amount` decimal(10,2) NOT NULL,
  `total` decimal(10,2) NOT NULL,
  PRIMARY KEY (`visit_id`),
  CONSTRAINT `fk_bill_visit` FOREIGN KEY (`visit_id`) REFERENCES `table_visit` (`visit_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_bill_calculation` CHECK ((`total` = ((`subtotal` - `discount_amount`) + `tax_amount`))),
  CONSTRAINT `chk_bill_discount` CHECK (((`discount_amount` >= 0) and (`discount_amount` <= `subtotal`))),
  CONSTRAINT `chk_bill_subtotal` CHECK ((`subtotal` >= 0)),
  CONSTRAINT `chk_bill_tax` CHECK ((`tax_amount` >= 0)),
  CONSTRAINT `chk_bill_total` CHECK ((`total` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `combo_choice`
--

DROP TABLE IF EXISTS `combo_choice`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `combo_choice` (
  `choice_id` int NOT NULL AUTO_INCREMENT,
  `group_id` int NOT NULL,
  `menu_item_id` int NOT NULL,
  `additional_price` decimal(10,2) NOT NULL DEFAULT '0.00',
  PRIMARY KEY (`choice_id`),
  UNIQUE KEY `uq_cc_group_item` (`group_id`,`menu_item_id`),
  KEY `fk_cc_group_idx` (`group_id`),
  KEY `fk_cc_menu_item_idx` (`menu_item_id`),
  CONSTRAINT `fk_cc_group` FOREIGN KEY (`group_id`) REFERENCES `combo_group` (`group_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_cc_menu_item` FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item` (`menu_item_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_cc_price` CHECK ((`additional_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `combo_group`
--

DROP TABLE IF EXISTS `combo_group`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `combo_group` (
  `group_id` int NOT NULL AUTO_INCREMENT,
  `menu_item_id` int NOT NULL,
  `name` varchar(100) NOT NULL,
  PRIMARY KEY (`group_id`),
  KEY `fk_cg_menu_item_idx` (`menu_item_id`),
  CONSTRAINT `fk_cg_menu_item` FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item` (`menu_item_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `customer_order`
--

DROP TABLE IF EXISTS `customer_order`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `customer_order` (
  `order_id` int NOT NULL AUTO_INCREMENT,
  `daily_order_number` int DEFAULT NULL,
  `order_date` date DEFAULT NULL,
  `visit_id` int NOT NULL,
  `status` enum('DRAFT','PENDING','PREPARING','READY','SERVED','CANCELLED') NOT NULL DEFAULT 'DRAFT',
  `payment_status` enum('PAID','UNPAID') NOT NULL DEFAULT 'UNPAID',
  `created_at` datetime NOT NULL,
  `submitted_at` datetime DEFAULT NULL,
  `closed_at` datetime DEFAULT NULL,
  `draft_visit_id` int GENERATED ALWAYS AS ((case when (`status` = _utf8mb4'DRAFT') then `visit_id` else NULL end)) STORED,
  PRIMARY KEY (`order_id`),
  UNIQUE KEY `uq_co_date_number` (`order_date`,`daily_order_number`),
  UNIQUE KEY `uq_co_draft_visit` (`draft_visit_id`),
  KEY `fk_co_visit_idx` (`visit_id`),
  CONSTRAINT `fk_co_visit` FOREIGN KEY (`visit_id`) REFERENCES `table_visit` (`visit_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_co_number` CHECK ((`daily_order_number` > 0))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `customisation_option`
--

DROP TABLE IF EXISTS `customisation_option`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `customisation_option` (
  `option_id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `additional_price` decimal(10,2) NOT NULL DEFAULT '0.00',
  `active` tinyint NOT NULL DEFAULT '1',
  PRIMARY KEY (`option_id`),
  UNIQUE KEY `uq_cuo_name` (`name`),
  CONSTRAINT `chk_cuo_active` CHECK ((`active` in (0,1))),
  CONSTRAINT `chk_cuo_price` CHECK ((`additional_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `discount`
--

DROP TABLE IF EXISTS `discount`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `discount` (
  `discount_id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `type` enum('PERCENTAGE','FIXED_AMOUNT') NOT NULL,
  `value` decimal(10,2) NOT NULL,
  `active` tinyint NOT NULL DEFAULT '1',
  PRIMARY KEY (`discount_id`),
  UNIQUE KEY `uq_discount_name` (`name`),
  CONSTRAINT `chk_discount_active` CHECK ((`active` in (0,1))),
  CONSTRAINT `chk_discount_percentage` CHECK (((`type` <> _utf8mb4'PERCENTAGE') or (`value` <= 100))),
  CONSTRAINT `chk_discount_value` CHECK ((`value` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `menu_category`
--

DROP TABLE IF EXISTS `menu_category`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `menu_category` (
  `category_id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `active` tinyint NOT NULL DEFAULT '1',
  PRIMARY KEY (`category_id`),
  UNIQUE KEY `uq_mc_name` (`name`),
  CONSTRAINT `chk_mc_active` CHECK ((`active` in (0,1)))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `menu_item`
--

DROP TABLE IF EXISTS `menu_item`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `menu_item` (
  `menu_item_id` int NOT NULL AUTO_INCREMENT,
  `name` varchar(100) NOT NULL,
  `description` text,
  `price` decimal(10,2) NOT NULL,
  `category_id` int NOT NULL,
  `available` tinyint NOT NULL DEFAULT '1',
  `combo` tinyint NOT NULL DEFAULT '0',
  PRIMARY KEY (`menu_item_id`),
  UNIQUE KEY `uq_mi_name` (`name`),
  KEY `fk_menu_item_category_idx` (`category_id`),
  CONSTRAINT `fk_menu_item_category` FOREIGN KEY (`category_id`) REFERENCES `menu_category` (`category_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_mi_available` CHECK ((`available` in (0,1))),
  CONSTRAINT `chk_mi_combo` CHECK ((`combo` in (0,1))),
  CONSTRAINT `chk_mi_price` CHECK ((`price` >= 0))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `menu_item_customisation`
--

DROP TABLE IF EXISTS `menu_item_customisation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `menu_item_customisation` (
  `menu_item_id` int NOT NULL,
  `option_id` int NOT NULL,
  PRIMARY KEY (`menu_item_id`,`option_id`),
  KEY `fk_mic_option_idx` (`option_id`),
  CONSTRAINT `fk_mic_menu_item` FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item` (`menu_item_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_mic_option` FOREIGN KEY (`option_id`) REFERENCES `customisation_option` (`option_id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `order_combo_customisation`
--

DROP TABLE IF EXISTS `order_combo_customisation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_combo_customisation` (
  `selection_id` int NOT NULL,
  `option_id` int NOT NULL,
  `charged_price` decimal(10,2) NOT NULL,
  PRIMARY KEY (`selection_id`,`option_id`),
  KEY `fk_occ_option_idx` (`option_id`),
  CONSTRAINT `fk_occ_option` FOREIGN KEY (`option_id`) REFERENCES `customisation_option` (`option_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_occ_selection` FOREIGN KEY (`selection_id`) REFERENCES `order_combo_selection` (`selection_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `chk_occ_price` CHECK ((`charged_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `order_combo_selection`
--

DROP TABLE IF EXISTS `order_combo_selection`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_combo_selection` (
  `selection_id` int NOT NULL AUTO_INCREMENT,
  `order_item_id` int NOT NULL,
  `group_id` int NOT NULL,
  `menu_item_id` int NOT NULL,
  `additional_price` decimal(10,2) NOT NULL,
  PRIMARY KEY (`selection_id`),
  UNIQUE KEY `uq_ocs_item_group` (`order_item_id`,`group_id`),
  KEY `fk_ocs_order_item_idx` (`order_item_id`),
  KEY `fk_ocs_group_idx` (`group_id`),
  KEY `fk_ocs_menu_item_idx` (`menu_item_id`),
  CONSTRAINT `fk_ocs_group` FOREIGN KEY (`group_id`) REFERENCES `combo_group` (`group_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_ocs_menu_item` FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item` (`menu_item_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_ocs_order_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_item` (`order_item_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `chk_ocs_price` CHECK ((`additional_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `order_item`
--

DROP TABLE IF EXISTS `order_item`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_item` (
  `order_item_id` int NOT NULL AUTO_INCREMENT,
  `order_id` int NOT NULL,
  `menu_item_id` int NOT NULL,
  `quantity` int NOT NULL,
  `unit_price` decimal(10,2) NOT NULL,
  PRIMARY KEY (`order_item_id`),
  KEY `fk_oi_order_idx` (`order_id`),
  KEY `fk_oi_menu_item_idx` (`menu_item_id`),
  CONSTRAINT `fk_oi_menu_item` FOREIGN KEY (`menu_item_id`) REFERENCES `menu_item` (`menu_item_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_oi_order` FOREIGN KEY (`order_id`) REFERENCES `customer_order` (`order_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `chk_oi_price` CHECK ((`unit_price` >= 0)),
  CONSTRAINT `chk_oi_quantity` CHECK ((`quantity` > 0))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `order_item_customisation`
--

DROP TABLE IF EXISTS `order_item_customisation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_item_customisation` (
  `order_item_id` int NOT NULL,
  `option_id` int NOT NULL,
  `charged_price` decimal(10,2) NOT NULL,
  PRIMARY KEY (`order_item_id`,`option_id`),
  KEY `fk_oic_option_idx` (`option_id`),
  CONSTRAINT `fk_oic_option` FOREIGN KEY (`option_id`) REFERENCES `customisation_option` (`option_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_oic_order_item` FOREIGN KEY (`order_item_id`) REFERENCES `order_item` (`order_item_id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `chk_oic_price` CHECK ((`charged_price` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `restaurant_table`
--

DROP TABLE IF EXISTS `restaurant_table`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `restaurant_table` (
  `table_id` int NOT NULL AUTO_INCREMENT,
  `table_number` int NOT NULL,
  `capacity` int NOT NULL,
  `status` enum('VACANT','RESERVED','OCCUPIED') NOT NULL DEFAULT 'VACANT',
  PRIMARY KEY (`table_id`),
  UNIQUE KEY `table_number_UNIQUE` (`table_number`),
  CONSTRAINT `chk_rt_capacity` CHECK ((`capacity` > 0)),
  CONSTRAINT `chk_rt_number` CHECK ((`table_number` > 0))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `table_visit`
--

DROP TABLE IF EXISTS `table_visit`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `table_visit` (
  `visit_id` int NOT NULL AUTO_INCREMENT,
  `table_id` int NOT NULL,
  `opened_at` datetime NOT NULL,
  `closed_at` datetime DEFAULT NULL,
  `discount_id` int DEFAULT NULL,
  `open_table_id` int GENERATED ALWAYS AS ((case when (`closed_at` is null) then `table_id` else NULL end)) STORED,
  PRIMARY KEY (`visit_id`),
  UNIQUE KEY `uq_tv_open_table` (`open_table_id`),
  KEY `fk_tv_table_idx` (`table_id`),
  KEY `fk_tv_discount_idx` (`discount_id`),
  CONSTRAINT `fk_tv_discount` FOREIGN KEY (`discount_id`) REFERENCES `discount` (`discount_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_tv_table` FOREIGN KEY (`table_id`) REFERENCES `restaurant_table` (`table_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `chk_tv_dates` CHECK (((`closed_at` is null) or (`closed_at` >= `opened_at`)))
) ENGINE=InnoDB AUTO_INCREMENT=2 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Table structure for table `user`
--

DROP TABLE IF EXISTS `user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user` (
  `user_id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(100) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  `full_name` varchar(150) NOT NULL,
  `role` enum('WAITER','KITCHEN_STAFF','MANAGER') NOT NULL,
  `active` tinyint NOT NULL DEFAULT '1',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `username_UNIQUE` (`username`),
  CONSTRAINT `chk_user_active` CHECK ((`active` in (0,1)))
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-12-12 10:26:15
