-- Sample history for the demo profile: 7 days per keyword, the last one today. NULL = not in the top 100.

INSERT INTO tracked_keyword (domain, keyword) VALUES
    ('embarkx.com', 'spring boot tutorial'),
    ('embarkx.com', 'java microservices course'),
    ('embarkx.com', 'spring ai tutorial'),
    ('embarkx.com', 'learn java online');

INSERT INTO competitor (owner_domain, competitor_domain) VALUES
    ('embarkx.com', 'baeldung.com'),
    ('embarkx.com', 'spring.io');

-- Climbs into the top 10 today -> "entered the top 10" alert
INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'embarkx.com', 'spring boot tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[16, 15, 14, 13, 12, 11, 8]) WITH ORDINALITY AS t(p, n);

-- Falls 6 places today -> "moved down 6 places" alert
INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'embarkx.com', 'java microservices course', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[9, 9, 8, 9, 10, 9, 15]) WITH ORDINALITY AS t(p, n);

-- Drops out of the top 100 today -> "dropped out of the top 100" alert
INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'embarkx.com', 'spring ai tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[45, 42, 40, 41, 39, 38, CAST(NULL AS INT)]) WITH ORDINALITY AS t(p, n);

-- Small, steady moves -> arrows but no alert
INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'embarkx.com', 'learn java online', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[26, 25, 25, 24, 23, 22, 20]) WITH ORDINALITY AS t(p, n);

-- Sample competitor rankings (captured from the same SearchApi calls)
INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'baeldung.com', 'spring boot tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[3, 3, 2, 2, 3, 3, 2]) WITH ORDINALITY AS t(p, n);

INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'baeldung.com', 'java microservices course', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[6, 5, 5, 6, 5, 5, 4]) WITH ORDINALITY AS t(p, n);

INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'baeldung.com', 'spring ai tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[4, 4, 4, 3, 3, 4, 3]) WITH ORDINALITY AS t(p, n);

INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'baeldung.com', 'learn java online', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[12, 11, 12, 11, 10, 11, 10]) WITH ORDINALITY AS t(p, n);

INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'spring.io', 'spring boot tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[1, 1, 1, 1, 1, 1, 1]) WITH ORDINALITY AS t(p, n);

INSERT INTO ranking (domain, keyword, checked_on, position)
SELECT 'spring.io', 'spring ai tutorial', DATEADD('DAY', n - 7, CURRENT_DATE), p
FROM UNNEST(ARRAY[2, 2, 2, 2, 2, 1, 1]) WITH ORDINALITY AS t(p, n);
