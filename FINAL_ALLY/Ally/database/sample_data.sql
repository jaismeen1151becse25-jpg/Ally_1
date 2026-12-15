USE ally;

INSERT INTO transactions (type, title, category, amount, transaction_date, note) VALUES
('INCOME',  'Monthly allowance', 'Allowance', 20000, DATE_SUB(CURDATE(), INTERVAL 150 DAY), ''),
('INCOME',  'Monthly allowance', 'Allowance', 20000, DATE_SUB(CURDATE(), INTERVAL 120 DAY), ''),
('INCOME',  'Monthly allowance', 'Allowance', 20000, DATE_SUB(CURDATE(), INTERVAL 90 DAY), ''),
('INCOME',  'Monthly allowance', 'Allowance', 20000, DATE_SUB(CURDATE(), INTERVAL 60 DAY), ''),
('INCOME',  'Monthly allowance', 'Allowance', 20000, DATE_SUB(CURDATE(), INTERVAL 30 DAY), ''),
('INCOME',  'Monthly allowance', 'Allowance', 20000, CURDATE(), ''),
('INCOME',  'Freelance logo work', 'Salary', 6500, DATE_SUB(CURDATE(), INTERVAL 3 DAY), 'Client payment'),
('INCOME',  'Part-time tutoring', 'Salary', 4200, DATE_SUB(CURDATE(), INTERVAL 40 DAY), ''),
('EXPENSE', 'Mess + canteen', 'Food', 5200, DATE_SUB(CURDATE(), INTERVAL 150 DAY), ''),
('EXPENSE', 'Mess + canteen', 'Food', 5600, DATE_SUB(CURDATE(), INTERVAL 120 DAY), ''),
('EXPENSE', 'Mess + canteen', 'Food', 4900, DATE_SUB(CURDATE(), INTERVAL 90 DAY), ''),
('EXPENSE', 'Mess + canteen', 'Food', 5300, DATE_SUB(CURDATE(), INTERVAL 60 DAY), ''),
('EXPENSE', 'Mess + canteen', 'Food', 5100, DATE_SUB(CURDATE(), INTERVAL 33 DAY), ''),
('EXPENSE', 'Groceries', 'Food', 1850, DATE_SUB(CURDATE(), INTERVAL 2 DAY), 'Weekly shop'),
('EXPENSE', 'Zomato order', 'Food', 640, DATE_SUB(CURDATE(), INTERVAL 1 DAY), ''),
('EXPENSE', 'Chai and snacks', 'Food', 320, CURDATE(), ''),
('EXPENSE', 'Semester books', 'Education', 3400, DATE_SUB(CURDATE(), INTERVAL 125 DAY), ''),
('EXPENSE', 'Online course', 'Education', 1299, DATE_SUB(CURDATE(), INTERVAL 5 DAY), 'Java Spring course'),
('EXPENSE', 'Printouts and stationery', 'Education', 450, DATE_SUB(CURDATE(), INTERVAL 4 DAY), ''),
('EXPENSE', 'New sneakers', 'Shopping', 2999, DATE_SUB(CURDATE(), INTERVAL 62 DAY), ''),
('EXPENSE', 'Hoodie', 'Shopping', 1799, DATE_SUB(CURDATE(), INTERVAL 7 DAY), ''),
('EXPENSE', 'Phone case', 'Shopping', 399, DATE_SUB(CURDATE(), INTERVAL 6 DAY), ''),
('EXPENSE', 'Bus pass', 'Travel', 800, DATE_SUB(CURDATE(), INTERVAL 31 DAY), ''),
('EXPENSE', 'Train tickets home', 'Travel', 1450, DATE_SUB(CURDATE(), INTERVAL 9 DAY), ''),
('EXPENSE', 'Auto rides', 'Travel', 360, DATE_SUB(CURDATE(), INTERVAL 1 DAY), ''),
('EXPENSE', 'Movie night', 'Entertainment', 700, DATE_SUB(CURDATE(), INTERVAL 8 DAY), ''),
('EXPENSE', 'Gaming top-up', 'Entertainment', 499, DATE_SUB(CURDATE(), INTERVAL 3 DAY), ''),
('EXPENSE', 'Pharmacy', 'Health', 540, DATE_SUB(CURDATE(), INTERVAL 11 DAY), ''),
('EXPENSE', 'Gym membership', 'Health', 1200, DATE_SUB(CURDATE(), INTERVAL 28 DAY), '');

INSERT INTO budgets (category, monthly_limit, month_key) VALUES
('Food',          6000, DATE_FORMAT(CURDATE(), '%Y-%m')),
('Shopping',      2500, DATE_FORMAT(CURDATE(), '%Y-%m')),
('Travel',        2000, DATE_FORMAT(CURDATE(), '%Y-%m')),
('Education',     2000, DATE_FORMAT(CURDATE(), '%Y-%m')),
('Entertainment', 1500, DATE_FORMAT(CURDATE(), '%Y-%m'));

INSERT INTO savings_goals (name, target_amount, saved_amount, deadline, product_url, monthly_contribution) VALUES
('New laptop',      65000, 28500, DATE_ADD(CURDATE(), INTERVAL 150 DAY), '', 5000),
('Goa trip fund',   15000,  9200, DATE_ADD(CURDATE(), INTERVAL 60 DAY),  '', 2500),
('Emergency fund',  30000,  7500, NULL,                                   '', 1500);

INSERT INTO goal_contributions (goal_id, amount, contributed_on)
SELECT id, 5000, DATE_SUB(CURDATE(), INTERVAL 35 DAY) FROM savings_goals WHERE name = 'New laptop' UNION ALL
SELECT id, 5000, DATE_SUB(CURDATE(), INTERVAL 5 DAY)  FROM savings_goals WHERE name = 'New laptop' UNION ALL
SELECT id, 2500, DATE_SUB(CURDATE(), INTERVAL 20 DAY) FROM savings_goals WHERE name = 'Goa trip fund' UNION ALL
SELECT id, 1500, DATE_SUB(CURDATE(), INTERVAL 9 DAY)  FROM savings_goals WHERE name = 'Emergency fund';

INSERT INTO groups_finance (name, purpose) VALUES ('Flat 302 roomies', 'Roommates');
SET @g = LAST_INSERT_ID();
INSERT INTO group_members (group_id, member_name) VALUES
(@g, 'You'), (@g, 'Aarav'), (@g, 'Meera'), (@g, 'Kabir');
INSERT INTO group_expenses (group_id, description, paid_by, amount, expense_date) VALUES
(@g, 'Monthly rent',      'Aarav', 16000, DATE_SUB(CURDATE(), INTERVAL 12 DAY)),
(@g, 'Wifi bill',         'You',    1200, DATE_SUB(CURDATE(), INTERVAL 8 DAY)),
(@g, 'Groceries',         'Meera',  2400, DATE_SUB(CURDATE(), INTERVAL 3 DAY)),
(@g, 'Pizza night',       'Kabir',   960, DATE_SUB(CURDATE(), INTERVAL 1 DAY));
INSERT INTO group_payments (group_id, from_member, to_member, amount, paid_on)
VALUES (@g, 'Kabir', 'Aarav', 500, DATE_SUB(CURDATE(), INTERVAL 1 DAY));

INSERT INTO lending_records (person_name, direction, amount, remaining_amount, due_date, status, note) VALUES
('Rohan',  'LENT',     2000, 1200, DATE_ADD(CURDATE(), INTERVAL 10 DAY), 'PENDING', 'For the hackathon registration'),
('Sneha',  'LENT',      500,  500, DATE_SUB(CURDATE(), INTERVAL 4 DAY),  'PENDING', 'Lunch money'),
('Dad',    'BORROWED', 3000, 3000, DATE_ADD(CURDATE(), INTERVAL 25 DAY), 'PENDING', 'Laptop repair'),
('Ishaan', 'LENT',      800,    0, DATE_SUB(CURDATE(), INTERVAL 20 DAY), 'SETTLED', 'Concert ticket');

INSERT INTO subscriptions (name, amount, billing_cycle, renewal_date, category, active) VALUES
('Spotify Student',  59,   'MONTHLY', DATE_ADD(CURDATE(), INTERVAL 6 DAY),   'Entertainment', TRUE),
('Netflix',          199,  'MONTHLY', DATE_ADD(CURDATE(), INTERVAL 14 DAY),  'Entertainment', TRUE),
('GitHub Copilot',   800,  'MONTHLY', DATE_ADD(CURDATE(), INTERVAL 20 DAY),  'Education',     TRUE),
('Cult.fit',         1200, 'MONTHLY', DATE_ADD(CURDATE(), INTERVAL 3 DAY),   'Health',        TRUE),
('Domain name',      999,  'YEARLY',  DATE_ADD(CURDATE(), INTERVAL 140 DAY), 'Education',     TRUE),
('Old gaming pass',  499,  'MONTHLY', DATE_ADD(CURDATE(), INTERVAL 9 DAY),   'Entertainment', FALSE);

INSERT INTO payment_reminders (title, amount, due_date, status, note) VALUES
('Hostel rent',       9500, DATE_ADD(CURDATE(), INTERVAL 2 DAY),  'UPCOMING', 'Pay before the 20th'),
('Electricity bill',   860, DATE_SUB(CURDATE(), INTERVAL 2 DAY),  'UPCOMING', ''),
('Mobile recharge',    399, DATE_ADD(CURDATE(), INTERVAL 7 DAY),  'UPCOMING', ''),
('Library fine',       150, DATE_SUB(CURDATE(), INTERVAL 10 DAY), 'PAID',     '');
UPDATE payment_reminders SET repeat_monthly = TRUE WHERE title IN ('Hostel rent', 'Mobile recharge');

INSERT INTO savings_challenges (title, target_amount, current_amount, start_date, end_date, status) VALUES
('30-Day Saver',    5000, 2100, DATE_SUB(CURDATE(), INTERVAL 12 DAY), DATE_ADD(CURDATE(), INTERVAL 18 DAY), 'ACTIVE'),
('No-spend weekend', 1000, 1000, DATE_SUB(CURDATE(), INTERVAL 14 DAY), DATE_SUB(CURDATE(), INTERVAL 12 DAY), 'COMPLETED');
