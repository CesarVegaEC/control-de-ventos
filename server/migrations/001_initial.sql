-- MySQL 8.0+ / MariaDB 10.6+. Ejecutar en una base EXCLUSIVA para este sistema.
SET NAMES utf8mb4;
SET time_zone = '+00:00';
CREATE TABLE users (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 username VARCHAR(80) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 display_name VARCHAR(120) NOT NULL,
 password_hash VARCHAR(255) NOT NULL,
 role ENUM('operator','admin') NOT NULL,
 active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
CREATE TABLE tokens (
 token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id BIGINT UNSIGNED NOT NULL,
 expires_at DATETIME(6) NOT NULL,
 FOREIGN KEY (user_id) REFERENCES users(id), INDEX(expires_at)
) ENGINE=InnoDB;
CREATE TABLE checkpoints (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 name VARCHAR(120) NOT NULL UNIQUE,
 active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;
INSERT INTO checkpoints(name) VALUES ('Acceso principal'), ('Acceso secundario');
CREATE TABLE buyers (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 identity_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 identity_suffix CHAR(4) CHARACTER SET ascii NOT NULL,
 name VARCHAR(120) NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
) ENGINE=InnoDB;
CREATE TABLE wristbands (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 number CHAR(5) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
 qr VARBINARY(6) NOT NULL UNIQUE,
 buyer_id BIGINT UNSIGNED NULL,
 state ENUM('outside','inside') NOT NULL DEFAULT 'outside',
 entered_at DATETIME(6) NULL,
 entered_checkpoint_id BIGINT UNSIGNED NULL,
 assigned_at DATETIME(6) NULL,
 assigned_by BIGINT UNSIGNED NULL,
 FOREIGN KEY (buyer_id) REFERENCES buyers(id),
 FOREIGN KEY (assigned_by) REFERENCES users(id),
 FOREIGN KEY (entered_checkpoint_id) REFERENCES checkpoints(id)
) ENGINE=InnoDB;
CREATE TABLE operations (
 id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
 user_id BIGINT UNSIGNED NOT NULL,
 request_hash CHAR(64) CHARACTER SET ascii NOT NULL,
 response_json MEDIUMTEXT NULL,
 http_status SMALLINT UNSIGNED NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;
CREATE TABLE audit (
 id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
 operation_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
 wristband_id BIGINT UNSIGNED NULL,
 actor_id BIGINT UNSIGNED NOT NULL,
 checkpoint_id BIGINT UNSIGNED NULL,
 event VARCHAR(24) CHARACTER SET ascii NOT NULL,
 result VARCHAR(40) CHARACTER SET ascii NOT NULL,
 previous_state VARCHAR(12) CHARACTER SET ascii NULL,
 next_state VARCHAR(12) CHARACTER SET ascii NULL,
 reason VARCHAR(500) NULL,
 client_ip VARCHAR(45) CHARACTER SET ascii NOT NULL,
 created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 FOREIGN KEY (operation_id) REFERENCES operations(id),
 FOREIGN KEY (wristband_id) REFERENCES wristbands(id),
 FOREIGN KEY (actor_id) REFERENCES users(id),
 FOREIGN KEY (checkpoint_id) REFERENCES checkpoints(id),
 INDEX(wristband_id, id), INDEX(created_at)
) ENGINE=InnoDB;
CREATE TABLE system_settings (id TINYINT PRIMARY KEY, imported BOOLEAN NOT NULL DEFAULT FALSE) ENGINE=InnoDB;
INSERT INTO system_settings(id) VALUES (1);
CREATE TABLE login_limits (
 bucket CHAR(64) CHARACTER SET ascii PRIMARY KEY,
 attempts INT NOT NULL,
 window_start DATETIME NOT NULL
) ENGINE=InnoDB;
