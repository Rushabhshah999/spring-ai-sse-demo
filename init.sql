CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS employee_allowance (
    employee_name VARCHAR(100) PRIMARY KEY,
    remote_days_used INT NOT NULL,
    travel_budget_eur DECIMAL(10,2) NOT NULL
);

INSERT INTO employee_allowance (employee_name, remote_days_used, travel_budget_eur)
VALUES
    ('Ru', 12, 1450.00),
    ('Sarah', 40, 320.50)
ON CONFLICT (employee_name) DO NOTHING;
