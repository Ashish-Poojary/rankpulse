-- Tracked (domain, keyword) pairs actively monitored on daily schedules.
CREATE TABLE IF NOT EXISTS tracked_keyword (
    domain  VARCHAR(255) NOT NULL,
    keyword VARCHAR(255) NOT NULL,
    PRIMARY KEY (domain, keyword)
);

-- Competitor domains compared against an owner domain using the same SearchApi call (0 extra credits).
CREATE TABLE IF NOT EXISTS competitor (
    owner_domain      VARCHAR(255) NOT NULL,
    competitor_domain VARCHAR(255) NOT NULL,
    PRIMARY KEY (owner_domain, competitor_domain)
);

-- One row per (domain, keyword, day). Primary key prevents duplicate daily API spend.
CREATE TABLE IF NOT EXISTS ranking (
    domain     VARCHAR(255) NOT NULL,
    keyword    VARCHAR(255) NOT NULL,
    checked_on DATE         NOT NULL,
    position   INT, -- 1-100, or NULL when not in the top 100
    PRIMARY KEY (domain, keyword, checked_on)
);
