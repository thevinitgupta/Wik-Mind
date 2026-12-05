# ADR-007: Database as processing job authority

Accepted.

Kafka wakes processing workers but PostgreSQL owns claim, lease, checkpoint, retry, and final job
state. Duplicate or reordered deliveries therefore cannot create a second processing run. Conditional
updates and a worker lease make state transitions atomic and recoverable.
