-- =============================================================================
-- Fictional sample shipment records for GENERATE_REPORT jobs
-- =============================================================================

INSERT INTO shipments (tracking_id, origin_city, destination_city, status, weight_kg, carrier_service, shipped_at, delivered_at) VALUES
('JF-TRK-10001', 'Atlanta, GA', 'Chicago, IL', 'DELIVERED', 4.25, 'JobFlow Ground', NOW() - INTERVAL '14 days', NOW() - INTERVAL '11 days'),
('JF-TRK-10002', 'Dallas, TX', 'Denver, CO', 'DELIVERED', 12.80, 'JobFlow Express', NOW() - INTERVAL '13 days', NOW() - INTERVAL '12 days'),
('JF-TRK-10003', 'Newark, NJ', 'Boston, MA', 'DELIVERED', 2.10, 'JobFlow Ground', NOW() - INTERVAL '12 days', NOW() - INTERVAL '10 days'),
('JF-TRK-10004', 'Seattle, WA', 'Portland, OR', 'DELIVERED', 7.40, 'JobFlow SameDay', NOW() - INTERVAL '11 days', NOW() - INTERVAL '11 days'),
('JF-TRK-10005', 'Miami, FL', 'Orlando, FL', 'DELAYED', 18.60, 'JobFlow Freight', NOW() - INTERVAL '10 days', NULL),
('JF-TRK-10006', 'Phoenix, AZ', 'Los Angeles, CA', 'DELIVERED', 5.50, 'JobFlow Ground', NOW() - INTERVAL '9 days', NOW() - INTERVAL '7 days'),
('JF-TRK-10007', 'Columbus, OH', 'Detroit, MI', 'DELIVERED', 3.15, 'JobFlow Express', NOW() - INTERVAL '9 days', NOW() - INTERVAL '8 days'),
('JF-TRK-10008', 'Memphis, TN', 'Nashville, TN', 'EXCEPTION', 9.90, 'JobFlow Ground', NOW() - INTERVAL '8 days', NULL),
('JF-TRK-10009', 'Charlotte, NC', 'Raleigh, NC', 'DELIVERED', 1.75, 'JobFlow Express', NOW() - INTERVAL '7 days', NOW() - INTERVAL '6 days'),
('JF-TRK-10010', 'Houston, TX', 'Austin, TX', 'DELIVERED', 6.30, 'JobFlow Ground', NOW() - INTERVAL '7 days', NOW() - INTERVAL '5 days'),
('JF-TRK-10011', 'San Jose, CA', 'Sacramento, CA', 'IN_TRANSIT', 11.20, 'JobFlow Ground', NOW() - INTERVAL '6 days', NULL),
('JF-TRK-10012', 'Minneapolis, MN', 'Milwaukee, WI', 'DELIVERED', 4.95, 'JobFlow Ground', NOW() - INTERVAL '6 days', NOW() - INTERVAL '4 days'),
('JF-TRK-10013', 'Philadelphia, PA', 'Pittsburgh, PA', 'DELAYED', 15.00, 'JobFlow Freight', NOW() - INTERVAL '5 days', NULL),
('JF-TRK-10014', 'Indianapolis, IN', 'Louisville, KY', 'DELIVERED', 2.80, 'JobFlow Express', NOW() - INTERVAL '5 days', NOW() - INTERVAL '4 days'),
('JF-TRK-10015', 'Salt Lake City, UT', 'Boise, ID', 'IN_TRANSIT', 8.45, 'JobFlow Ground', NOW() - INTERVAL '4 days', NULL),
('JF-TRK-10016', 'Kansas City, MO', 'St. Louis, MO', 'DELIVERED', 3.60, 'JobFlow Ground', NOW() - INTERVAL '4 days', NOW() - INTERVAL '2 days'),
('JF-TRK-10017', 'Tampa, FL', 'Jacksonville, FL', 'EXCEPTION', 21.40, 'JobFlow Freight', NOW() - INTERVAL '3 days', NULL),
('JF-TRK-10018', 'Baltimore, MD', 'Richmond, VA', 'DELIVERED', 1.95, 'JobFlow Express', NOW() - INTERVAL '3 days', NOW() - INTERVAL '2 days'),
('JF-TRK-10019', 'San Diego, CA', 'Las Vegas, NV', 'IN_TRANSIT', 6.80, 'JobFlow Ground', NOW() - INTERVAL '2 days', NULL),
('JF-TRK-10020', 'Cleveland, OH', 'Cincinnati, OH', 'DELIVERED', 5.10, 'JobFlow Ground', NOW() - INTERVAL '2 days', NOW() - INTERVAL '1 day'),
('JF-TRK-10021', 'New Orleans, LA', 'Baton Rouge, LA', 'PENDING_PICKUP', 14.20, 'JobFlow Freight', NOW() - INTERVAL '1 day', NULL),
('JF-TRK-10022', 'Omaha, NE', 'Des Moines, IA', 'IN_TRANSIT', 3.90, 'JobFlow Ground', NOW() - INTERVAL '1 day', NULL),
('JF-TRK-10023', 'Albuquerque, NM', 'El Paso, TX', 'DELAYED', 10.60, 'JobFlow Ground', NOW() - INTERVAL '18 hours', NULL),
('JF-TRK-10024', 'Reno, NV', 'San Francisco, CA', 'PENDING_PICKUP', 2.40, 'JobFlow Express', NOW() - INTERVAL '12 hours', NULL),
('JF-TRK-10025', 'Buffalo, NY', 'Albany, NY', 'IN_TRANSIT', 7.15, 'JobFlow Ground', NOW() - INTERVAL '6 hours', NULL);
