-- Seed data for demo: pre-populate some orders so health checks show interesting data
INSERT INTO orders (product, quantity, price, status, created_at) VALUES ('Laptop', 1, 999.99, 'COMPLETED', NOW());
INSERT INTO orders (product, quantity, price, status, created_at) VALUES ('Phone', 2, 499.99, 'PENDING', NOW());
INSERT INTO orders (product, quantity, price, status, created_at) VALUES ('Tablet', 1, 349.99, 'PROCESSING', NOW());
INSERT INTO orders (product, quantity, price, status, created_at) VALUES ('Monitor', 3, 299.99, 'COMPLETED', NOW());
INSERT INTO orders (product, quantity, price, status, created_at) VALUES ('Keyboard', 5, 79.99, 'FAILED', NOW());
