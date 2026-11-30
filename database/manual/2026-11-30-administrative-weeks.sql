-- Run ONCE, on the selected savings database, before starting the new backend.
-- The agreed opening Wednesday is fixed; it must not move with the deployment date.
CREATE TABLE administrative_account (
  user_id INT NOT NULL PRIMARY KEY,
  start_date DATE NOT NULL,
  CONSTRAINT fk_administrative_account_user FOREIGN KEY (user_id) REFERENCES user(user_id)
) ENGINE=InnoDB;

CREATE TABLE administrative_allocation (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL,
  pago_id INT NOT NULL,
  week_date DATE NOT NULL,
  amount DECIMAL(10,2) NOT NULL,
  UNIQUE KEY uq_administrative_payment_week (pago_id, week_date),
  KEY ix_administrative_user_week (user_id, week_date),
  CONSTRAINT fk_administrative_allocation_account FOREIGN KEY (user_id) REFERENCES administrative_account(user_id),
  CONSTRAINT fk_administrative_allocation_pago FOREIGN KEY (pago_id) REFERENCES pago(id),
  CONSTRAINT ck_administrative_amount CHECK (amount > 0 AND amount <= 1)
) ENGINE=InnoDB;

DELIMITER $$
CREATE PROCEDURE initialize_administrative_20261202()
BEGIN
  DECLARE finished BOOLEAN DEFAULT FALSE;
  DECLARE member_id INT;
  DECLARE payment_id INT;
  DECLARE payment_date DATE;
  DECLARE week DATE;
  DECLARE remaining DECIMAL(10,2);
  DECLARE covered DECIMAL(10,2);
  DECLARE applied DECIMAL(10,2);
  DECLARE historical CURSOR FOR
    SELECT a.user_id, p.id, p.fecha, p.monto
    FROM administrative_account a JOIN user u ON u.user_id=a.user_id
    JOIN pago p ON p.cedula=u.number_id
    WHERE p.tipo_pago='ADMINISTRATIVO' AND p.fecha>=a.start_date AND p.monto>0
    ORDER BY p.fecha,p.id;
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET finished=TRUE;
  DECLARE EXIT HANDLER FOR SQLEXCEPTION BEGIN ROLLBACK; RESIGNAL; END;

  START TRANSACTION;
  INSERT INTO administrative_account(user_id,start_date)
  SELECT DISTINCT d.user_id, '2026-12-02'
  FROM default_payment d
  WHERE LOWER(TRIM(d.payment_name))='administrativo'
    AND EXISTS (
      SELECT 1 FROM user_savings_box b
      WHERE b.user_id=d.user_id AND b.box_count>0
        AND b.id=(SELECT b2.id FROM user_savings_box b2 WHERE b2.user_id=d.user_id
                  ORDER BY b2.updated_at DESC,b2.id DESC LIMIT 1)
    );

  -- Recognize cash already collected since the opening date without creating cash again.
  -- Excess historical amounts are NOT assigned to future Wednesdays.
  OPEN historical;
  read_payments: LOOP
    FETCH historical INTO member_id,payment_id,payment_date,remaining;
    IF finished THEN LEAVE read_payments; END IF;
    SET week='2026-12-02';
    WHILE week<=payment_date AND remaining>0 DO
      SELECT COALESCE(SUM(amount),0) INTO covered
      FROM administrative_allocation WHERE user_id=member_id AND week_date=week;
      SET applied=LEAST(remaining,GREATEST(0,1-covered));
      IF applied>0 THEN
        INSERT INTO administrative_allocation(user_id,pago_id,week_date,amount)
        VALUES(member_id,payment_id,week,applied);
        SET remaining=remaining-applied;
      END IF;
      SET week=DATE_ADD(week,INTERVAL 7 DAY);
    END WHILE;
  END LOOP;
  CLOSE historical;
  COMMIT;
END$$
DELIMITER ;
CALL initialize_administrative_20261202();
DROP PROCEDURE initialize_administrative_20261202;
