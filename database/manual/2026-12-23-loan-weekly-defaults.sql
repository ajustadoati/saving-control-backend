-- Run after 2026-12-23-loan-weekly.sql with a verified backup and payments paused.
-- Updates existing P1/P2 defaults IN PLACE and creates missing positive ones.
-- Existing IDs and all other concepts are preserved. Safe to repeat serially.
-- Historical payments, loan balances, funds and distributions are NOT changed.
-- Opening configuration at 2026-12-23; Pagos computes actual weekly arrears/credit.
DROP TEMPORARY TABLE IF EXISTS tmp_loan_weekly_defaults;
CREATE TEMPORARY TABLE tmp_loan_weekly_defaults (
  user_id INT NOT NULL,
  payment_name VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL,
  amount DECIMAL(14,2) NOT NULL
) ENGINE=InnoDB;

START TRANSACTION;

INSERT INTO tmp_loan_weekly_defaults (user_id, payment_name, amount)
SELECT account.user_id,
  CASE
    WHEN component.is_principal = 1 AND account.loan_type_id = 1 THEN 'Abono a préstamo'
    WHEN component.is_principal = 1 THEN 'Abono préstamos 2'
    WHEN account.loan_type_id = 1 THEN 'Interés de préstamo'
    ELSE 'Interés préstamos 2'
  END,
  CASE WHEN component.is_principal = 1
    THEN LEAST(account.balance,
      GREATEST(0.01, ROUND(account.balance *
        CASE WHEN account.loan_type_id = 1 THEN 0.02 ELSE 0.04 END, 2)))
    ELSE CEILING(GREATEST(0, account.balance *
      CASE WHEN account.loan_type_id = 1 THEN 0.005 ELSE 0.01 END
      - COALESCE((SELECT e.credit_after FROM loan_weekly_event e
        WHERE e.user_id = account.user_id AND e.loan_type_id = account.loan_type_id
        ORDER BY e.id DESC LIMIT 1), 0)))
  END
FROM (
  SELECT u.user_id, t.loan_type_id, GREATEST(0, COALESCE(SUM(l.loan_balance), 0)) AS balance
  FROM user u
  CROSS JOIN loan_type t
  LEFT JOIN loan l ON l.user_id = u.user_id AND l.loan_type_id = t.loan_type_id
    AND l.start_date <= '2026-12-23'
  WHERE t.loan_type_id IN (1, 2)
  GROUP BY u.user_id, t.loan_type_id
) account
CROSS JOIN (SELECT 1 AS is_principal UNION ALL SELECT 0) component;

UPDATE default_payment existing
JOIN tmp_loan_weekly_defaults calculated ON calculated.user_id = existing.user_id
  AND CONVERT(LOWER(TRIM(existing.payment_name)) USING utf8mb4) COLLATE utf8mb4_unicode_ci
    = calculated.payment_name COLLATE utf8mb4_unicode_ci
SET existing.amount = calculated.amount;

INSERT INTO default_payment (user_id, payment_name, amount)
SELECT calculated.user_id, calculated.payment_name, calculated.amount
FROM tmp_loan_weekly_defaults calculated
WHERE calculated.amount > 0
  AND NOT EXISTS (
    SELECT 1 FROM default_payment existing
    WHERE existing.user_id = calculated.user_id
      AND CONVERT(LOWER(TRIM(existing.payment_name)) USING utf8mb4) COLLATE utf8mb4_unicode_ci
        = calculated.payment_name COLLATE utf8mb4_unicode_ci
  );

COMMIT;
DROP TEMPORARY TABLE tmp_loan_weekly_defaults;
