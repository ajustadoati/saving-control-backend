# Weekly administrative control

- Opening Wednesday: 2026-12-02, fixed at rollout; $1 per Wednesday.
- The migration enrolls only existing members with a positive latest savings-box count and an Administrative default. Membership is snapshotted so deleting a default cannot erase debt.
- New enrollment, exemptions and changes of weekly price are outside this initial rollout. Creating a new default later does not retroactively enroll someone.
- Dates before the opening Wednesday keep legacy behavior.
- The balance is computed from elapsed Wednesdays and explicit allocations, not a scheduler or mutable balance column.
- The date selected for payment is used to check eligible weeks. Future dates and overpayments are rejected on the backend. A smaller payment is allowed, oldest first; cents are supported.
- Existing ADMINISTRATIVO cash entries from the opening date are recognized by the one-time migration. Excess historical payments are not moved to future weeks. No cash, contribution or funds rows are recreated.
- One new receipt/report entry is saved per administrative abono, with one contribution_payment and allocations per covered week. Reversal removes only allocations linked to that receipt; other weeks remain covered.
- Review this query after migration to identify historical amounts that require a decision, rather than silently applying them as advance payments:

```sql
SELECT p.id, p.fecha, p.monto,
       p.monto - COALESCE(SUM(a.amount), 0) AS historical_unallocated
FROM pago p
JOIN user u ON u.number_id=p.cedula
JOIN administrative_account account ON account.user_id=u.user_id
LEFT JOIN administrative_allocation a ON a.pago_id=p.id
WHERE p.tipo_pago='ADMINISTRATIVO' AND p.fecha>=account.start_date
GROUP BY p.id,p.fecha,p.monto
HAVING historical_unallocated<>0;
```

Back up the selected database and apply the SQL once before starting the backend. Deployment must be coordinated; do not leave an older backend collecting administrative payments after the migration, since it will not save allocations. Keep tables if rolling back code. Do not infer new links by date or rerun enrollment with a moving start date.
