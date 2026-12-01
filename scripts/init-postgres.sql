-- =============================================================================
-- JobFlow PostgreSQL Initialization Script (Run in pgAdmin 4 as superuser)
-- Replace CHANGE_ME_DB_PASSWORD with your own strong password before running!
-- =============================================================================

-- Step 1: Run in the 'postgres' database Query Tool
CREATE USER jobflow_user WITH LOGIN PASSWORD 'CHANGE_ME_DB_PASSWORD';

-- Step 2: Run each CREATE DATABASE statement separately in pgAdmin 4
CREATE DATABASE jobflow OWNER jobflow_user;
CREATE DATABASE jobflow_test OWNER jobflow_user;

-- Step 3: Open Query Tool inside 'jobflow' and run:
GRANT ALL ON SCHEMA public TO jobflow_user;

-- Step 4: Open Query Tool inside 'jobflow_test' and run:
GRANT ALL ON SCHEMA public TO jobflow_user;
