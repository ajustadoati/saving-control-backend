-- Apply ONCE to a backed-up savings database BEFORE deploying the new backend.
-- No existing payments, balances, distributions or defaults are rewritten.
CREATE TABLE loan_weekly_charge (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL, loan_type_id INT NOT NULL, week_date DATE NOT NULL,
  opening_balance DECIMAL(14,2) NOT NULL, principal_minimum DECIMAL(14,2) NOT NULL,
  interest_due DECIMAL(18,6) NOT NULL,
  UNIQUE KEY uq_loan_weekly_charge(user_id,loan_type_id,week_date),
  FOREIGN KEY(user_id) REFERENCES user(user_id),
  FOREIGN KEY(loan_type_id) REFERENCES loan_type(loan_type_id)
) ENGINE=InnoDB;

CREATE TABLE loan_weekly_event (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id INT NOT NULL, loan_type_id INT NOT NULL, registration_date DATE NOT NULL,
  principal_pago_id INT NULL, interest_pago_id INT NULL,
  credit_before DECIMAL(18,6) NOT NULL, credit_after DECIMAL(18,6) NOT NULL,
  principal_cash DECIMAL(14,2) NOT NULL, interest_cash DECIMAL(14,2) NOT NULL,
  KEY ix_loan_weekly_event(user_id,loan_type_id,id),
  FOREIGN KEY(user_id) REFERENCES user(user_id),
  FOREIGN KEY(loan_type_id) REFERENCES loan_type(loan_type_id),
  FOREIGN KEY(principal_pago_id) REFERENCES pago(id),
  FOREIGN KEY(interest_pago_id) REFERENCES pago(id)
) ENGINE=InnoDB;

CREATE TABLE loan_weekly_allocation (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  event_id BIGINT NOT NULL, charge_id BIGINT NOT NULL,
  principal BOOLEAN NOT NULL, amount DECIMAL(18,6) NOT NULL,
  FOREIGN KEY(event_id) REFERENCES loan_weekly_event(id),
  FOREIGN KEY(charge_id) REFERENCES loan_weekly_charge(id),
  CHECK(amount>0)
) ENGINE=InnoDB;

ALTER TABLE loan_payment ADD COLUMN weekly_event_id BIGINT NULL,
  ADD CONSTRAINT fk_loan_payment_weekly_event FOREIGN KEY(weekly_event_id) REFERENCES loan_weekly_event(id);
