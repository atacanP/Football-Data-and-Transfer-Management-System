-- ============================================================================
-- CME3401 Database Management Systems — Transfermarkt Clone Upgrade & Seed
-- Idempotent PostgreSQL 19 Script
-- ============================================================================

-- 1. TRIGGERS (PL/pgSQL)
-- Keep existing trg_check_contract_age intact.

CREATE OR REPLACE FUNCTION fn_sync_market_value()
RETURNS TRIGGER AS $$
BEGIN
    UPDATE player
    SET current_market_value = NEW.market_value
    WHERE player_id = NEW.player_id;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_sync_market_value ON value_history;
CREATE TRIGGER trg_sync_market_value
    AFTER INSERT ON value_history
    FOR EACH ROW
    EXECUTE FUNCTION fn_sync_market_value();


CREATE OR REPLACE FUNCTION fn_sync_injury_status()
RETURNS TRIGGER AS $$
BEGIN
    IF NEW.expected_return_date >= CURRENT_DATE THEN
        UPDATE player
        SET availability_status = 'Injured'
        WHERE player_id = NEW.player_id;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

DROP TRIGGER IF EXISTS trg_sync_injury_status ON injury_history;
CREATE TRIGGER trg_sync_injury_status
    AFTER INSERT ON injury_history
    FOR EACH ROW
    EXECUTE FUNCTION fn_sync_injury_status();


-- 2. COMPOSITE INDEXES
CREATE INDEX IF NOT EXISTS idx_transfer_date_desc
    ON transfer (transfer_date DESC);

CREATE INDEX IF NOT EXISTS idx_match_league_date
    ON match (league_id, match_date DESC);

CREATE INDEX IF NOT EXISTS idx_pms_player_rating
    ON player_match_stat (player_id, rating DESC);


-- 3. VIEWS
DROP VIEW IF EXISTS vw_player_overview;
CREATE VIEW vw_player_overview AS
SELECT
    p.player_id,
    (p.first_name::text || ' ' || p.last_name::text) AS full_name,
    EXTRACT(YEAR FROM age(CURRENT_DATE::timestamp with time zone, p.date_of_birth::timestamp with time zone))::integer AS age,
    p.date_of_birth,
    p.nationality,
    p.primary_position,
    p.preferred_foot,
    p.current_market_value,
    p.availability_status,
    p.club_id,
    COALESCE(c.name, 'Free Agent'::character varying) AS club_name,
    c.league_id,
    COALESCE(l.name, '-'::character varying) AS league_name,
    ct.end_date AS contract_end_date,
    ct.weekly_salary,
    ct.buyout_clause,
    ag.name AS agent_name,
    COALESCE(st.appearances, 0) AS appearances,
    COALESCE(st.total_goals, 0) AS total_goals,
    COALESCE(st.total_assists, 0) AS total_assists,
    COALESCE(st.avg_rating, 0.00) AS avg_rating
FROM player p
LEFT JOIN club c ON p.club_id = c.club_id
LEFT JOIN league l ON c.league_id = l.league_id
LEFT JOIN LATERAL (
    SELECT end_date, weekly_salary, buyout_clause, agent_id
    FROM contract
    WHERE player_id = p.player_id AND status = 'Active'
    ORDER BY end_date DESC
    LIMIT 1
) ct ON TRUE
LEFT JOIN agent ag ON ct.agent_id = ag.agent_id
LEFT JOIN (
    SELECT
        player_id,
        COUNT(*)::integer AS appearances,
        COALESCE(SUM(goals), 0)::integer AS total_goals,
        COALESCE(SUM(assists), 0)::integer AS total_assists,
        ROUND(AVG(rating), 2) AS avg_rating
    FROM player_match_stat
    GROUP BY player_id
) st ON p.player_id = st.player_id;


DROP VIEW IF EXISTS vw_league_standings;
CREATE VIEW vw_league_standings AS
WITH match_results AS (
    SELECT
        m.league_id,
        m.home_club_id AS club_id,
        1 AS played,
        CASE WHEN m.home_score > m.away_score THEN 1 ELSE 0 END AS won,
        CASE WHEN m.home_score = m.away_score THEN 1 ELSE 0 END AS drawn,
        CASE WHEN m.home_score < m.away_score THEN 1 ELSE 0 END AS lost,
        m.home_score AS goals_for,
        m.away_score AS goals_against,
        CASE
            WHEN m.home_score > m.away_score THEN 3
            WHEN m.home_score = m.away_score THEN 1
            ELSE 0
        END AS points
    FROM match m
    WHERE m.home_score IS NOT NULL AND m.away_score IS NOT NULL

    UNION ALL

    SELECT
        m.league_id,
        m.away_club_id AS club_id,
        1 AS played,
        CASE WHEN m.away_score > m.home_score THEN 1 ELSE 0 END AS won,
        CASE WHEN m.away_score = m.home_score THEN 1 ELSE 0 END AS drawn,
        CASE WHEN m.away_score < m.home_score THEN 1 ELSE 0 END AS lost,
        m.away_score AS goals_for,
        m.home_score AS goals_against,
        CASE
            WHEN m.away_score > m.home_score THEN 3
            WHEN m.away_score = m.home_score THEN 1
            ELSE 0
        END AS points
    FROM match m
    WHERE m.home_score IS NOT NULL AND m.away_score IS NOT NULL
),
club_values AS (
    SELECT club_id, COALESCE(SUM(current_market_value), 0) AS squad_market_value
    FROM player
    WHERE club_id IS NOT NULL
    GROUP BY club_id
)
SELECT
    l.league_id,
    l.name AS league_name,
    c.club_id,
    c.name AS club_name,
    COALESCE(SUM(mr.played), 0)::integer AS played,
    COALESCE(SUM(mr.won), 0)::integer AS won,
    COALESCE(SUM(mr.drawn), 0)::integer AS drawn,
    COALESCE(SUM(mr.lost), 0)::integer AS lost,
    COALESCE(SUM(mr.goals_for), 0)::integer AS goals_for,
    COALESCE(SUM(mr.goals_against), 0)::integer AS goals_against,
    (COALESCE(SUM(mr.goals_for), 0) - COALESCE(SUM(mr.goals_against), 0))::integer AS goal_difference,
    COALESCE(SUM(mr.points), 0)::integer AS points,
    COALESCE(cv.squad_market_value, 0) AS squad_market_value
FROM club c
JOIN league l ON c.league_id = l.league_id
LEFT JOIN match_results mr ON mr.club_id = c.club_id AND mr.league_id = l.league_id
LEFT JOIN club_values cv ON cv.club_id = c.club_id
GROUP BY l.league_id, l.name, c.club_id, c.name, cv.squad_market_value;


DROP VIEW IF EXISTS vw_club_financials;
CREATE VIEW vw_club_financials AS
WITH squad AS (
    SELECT
        p.club_id,
        COUNT(*)::integer AS squad_size,
        COALESCE(SUM(p.current_market_value), 0) AS total_squad_value,
        ROUND(AVG(EXTRACT(YEAR FROM age(CURRENT_DATE::timestamp with time zone, p.date_of_birth::timestamp with time zone))), 1) AS avg_player_age
    FROM player p
    WHERE p.club_id IS NOT NULL
    GROUP BY p.club_id
),
wages AS (
    SELECT
        ct.club_id,
        COALESCE(SUM(ct.weekly_salary), 0) AS weekly_wage_bill
    FROM contract ct
    WHERE ct.status = 'Active'
    GROUP BY ct.club_id
),
inc AS (
    SELECT from_club_id AS club_id, COALESCE(SUM(transfer_fee), 0) AS transfer_income
    FROM transfer
    WHERE from_club_id IS NOT NULL
    GROUP BY from_club_id
),
spd AS (
    SELECT to_club_id AS club_id, COALESCE(SUM(transfer_fee), 0) AS transfer_spending
    FROM transfer
    WHERE to_club_id IS NOT NULL
    GROUP BY to_club_id
)
SELECT
    c.club_id,
    c.name AS club_name,
    c.country,
    c.foundation_year,
    c.stadium_name,
    c.budget,
    c.league_id,
    l.name AS league_name,
    COALESCE(sq.squad_size, 0) AS squad_size,
    COALESCE(sq.total_squad_value, 0) AS total_squad_value,
    COALESCE(sq.avg_player_age, 0.0) AS avg_player_age,
    COALESCE(wg.weekly_wage_bill, 0) AS weekly_wage_bill,
    (COALESCE(wg.weekly_wage_bill, 0) * 52) AS annual_wage_bill,
    COALESCE(inc.transfer_income, 0) AS transfer_income,
    COALESCE(spd.transfer_spending, 0) AS transfer_spending,
    (COALESCE(inc.transfer_income, 0) - COALESCE(spd.transfer_spending, 0)) AS net_transfer_balance
FROM club c
JOIN league l ON c.league_id = l.league_id
LEFT JOIN squad sq ON sq.club_id = c.club_id
LEFT JOIN wages wg ON wg.club_id = c.club_id
LEFT JOIN inc ON inc.club_id = c.club_id
LEFT JOIN spd ON spd.club_id = c.club_id;


-- 4. RICH REALISTIC DATASET (IDEMPOTENT)
DO $$
DECLARE
    v_super_lig_id INT;
    v_premier_id   INT;
    v_laliga_id    INT;
    v_bundes_id    INT;
    v_seriea_id    INT;

    v_gs_id   INT; v_fb_id   INT; v_bjk_id  INT; v_ts_id   INT;
    v_ars_id  INT; v_mci_id  INT; v_liv_id  INT; v_che_id  INT;
    v_rma_id  INT; v_fcb_id  INT; v_atm_id  INT;
    v_bay_id  INT; v_bvb_id  INT; v_lev_id  INT;
    v_int_id  INT; v_mil_id  INT; v_juv_id  INT;

    v_ag1 INT; v_ag2 INT; v_ag3 INT; v_ag4 INT; v_ag5 INT;
    v_ag6 INT; v_ag7 INT; v_ag8 INT; v_ag9 INT; v_ag10 INT;

    p_rec RECORD;
    m_rec RECORD;
    v_pid INT;
    v_mid INT;
    v_base_val NUMERIC;
    v_cnt INT;
BEGIN
    -- 4.1 Leagues (5 major leagues)
    INSERT INTO league (name, country, tier, season)
    SELECT 'Trendyol Süper Lig', 'Turkey', 1, '2026/2027'
    WHERE NOT EXISTS (SELECT 1 FROM league WHERE name = 'Trendyol Süper Lig');

    INSERT INTO league (name, country, tier, season)
    SELECT 'Premier League', 'England', 1, '2026/2027'
    WHERE NOT EXISTS (SELECT 1 FROM league WHERE name = 'Premier League');

    INSERT INTO league (name, country, tier, season)
    SELECT 'LaLiga', 'Spain', 1, '2026/2027'
    WHERE NOT EXISTS (SELECT 1 FROM league WHERE name = 'LaLiga');

    INSERT INTO league (name, country, tier, season)
    SELECT 'Bundesliga', 'Germany', 1, '2026/2027'
    WHERE NOT EXISTS (SELECT 1 FROM league WHERE name = 'Bundesliga');

    INSERT INTO league (name, country, tier, season)
    SELECT 'Serie A', 'Italy', 1, '2026/2027'
    WHERE NOT EXISTS (SELECT 1 FROM league WHERE name = 'Serie A');

    SELECT league_id INTO v_super_lig_id FROM league WHERE name = 'Trendyol Süper Lig' LIMIT 1;
    SELECT league_id INTO v_premier_id   FROM league WHERE name = 'Premier League' LIMIT 1;
    SELECT league_id INTO v_laliga_id    FROM league WHERE name = 'LaLiga' LIMIT 1;
    SELECT league_id INTO v_bundes_id    FROM league WHERE name = 'Bundesliga' LIMIT 1;
    SELECT league_id INTO v_seriea_id    FROM league WHERE name = 'Serie A' LIMIT 1;

    -- 4.2 Clubs (17 clubs)
    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Galatasaray SK', 1905, 'Turkey', 'RAMS Park', 65000000, v_super_lig_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Galatasaray SK');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Fenerbahçe SK', 1907, 'Turkey', 'Ülker Stadyumu', 60000000, v_super_lig_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Fenerbahçe SK');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Beşiktaş JK', 1903, 'Turkey', 'Tüpraş Stadyumu', 42000000, v_super_lig_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Beşiktaş JK');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Trabzonspor', 1967, 'Turkey', 'Papara Park', 28000000, v_super_lig_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Trabzonspor');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Arsenal FC', 1886, 'England', 'Emirates Stadium', 185000000, v_premier_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Arsenal FC');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Manchester City FC', 1880, 'England', 'Etihad Stadium', 240000000, v_premier_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Manchester City FC');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Liverpool FC', 1892, 'England', 'Anfield', 175000000, v_premier_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Liverpool FC');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Chelsea FC', 1905, 'England', 'Stamford Bridge', 165000000, v_premier_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Chelsea FC');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Real Madrid CF', 1902, 'Spain', 'Santiago Bernabéu', 250000000, v_laliga_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Real Madrid CF');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'FC Barcelona', 1899, 'Spain', 'Spotify Camp Nou', 130000000, v_laliga_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'FC Barcelona');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Atlético Madrid', 1903, 'Spain', 'Cívitas Metropolitano', 110000000, v_laliga_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Atlético Madrid');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'FC Bayern Munich', 1900, 'Germany', 'Allianz Arena', 210000000, v_bundes_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'FC Bayern Munich');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Borussia Dortmund', 1909, 'Germany', 'Signal Iduna Park', 95000000, v_bundes_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Borussia Dortmund');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Bayer 04 Leverkusen', 1904, 'Germany', 'BayArena', 105000000, v_bundes_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Bayer 04 Leverkusen');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Inter Milan', 1908, 'Italy', 'San Siro', 115000000, v_seriea_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Inter Milan');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'AC Milan', 1899, 'Italy', 'San Siro', 100000000, v_seriea_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'AC Milan');

    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT 'Juventus FC', 1897, 'Italy', 'Allianz Stadium', 125000000, v_seriea_id
    WHERE NOT EXISTS (SELECT 1 FROM club WHERE name = 'Juventus FC');

    SELECT club_id INTO v_gs_id  FROM club WHERE name = 'Galatasaray SK' LIMIT 1;
    SELECT club_id INTO v_fb_id  FROM club WHERE name = 'Fenerbahçe SK' LIMIT 1;
    SELECT club_id INTO v_bjk_id FROM club WHERE name = 'Beşiktaş JK' LIMIT 1;
    SELECT club_id INTO v_ts_id  FROM club WHERE name = 'Trabzonspor' LIMIT 1;
    SELECT club_id INTO v_ars_id FROM club WHERE name = 'Arsenal FC' LIMIT 1;
    SELECT club_id INTO v_mci_id FROM club WHERE name = 'Manchester City FC' LIMIT 1;
    SELECT club_id INTO v_liv_id FROM club WHERE name = 'Liverpool FC' LIMIT 1;
    SELECT club_id INTO v_che_id FROM club WHERE name = 'Chelsea FC' LIMIT 1;
    SELECT club_id INTO v_rma_id FROM club WHERE name = 'Real Madrid CF' LIMIT 1;
    SELECT club_id INTO v_fcb_id FROM club WHERE name = 'FC Barcelona' LIMIT 1;
    SELECT club_id INTO v_atm_id FROM club WHERE name = 'Atlético Madrid' LIMIT 1;
    SELECT club_id INTO v_bay_id FROM club WHERE name = 'FC Bayern Munich' LIMIT 1;
    SELECT club_id INTO v_bvb_id FROM club WHERE name = 'Borussia Dortmund' LIMIT 1;
    SELECT club_id INTO v_lev_id FROM club WHERE name = 'Bayer 04 Leverkusen' LIMIT 1;
    SELECT club_id INTO v_int_id FROM club WHERE name = 'Inter Milan' LIMIT 1;
    SELECT club_id INTO v_mil_id FROM club WHERE name = 'AC Milan' LIMIT 1;
    SELECT club_id INTO v_juv_id FROM club WHERE name = 'Juventus FC' LIMIT 1;

    -- 4.3 Agents (10 licensed FIFA agents)
    INSERT INTO agent (name, agency_name, contact_email) VALUES
        ('Jorge Mendes', 'Gestifute', 'jmendes@gestifute.example.com'),
        ('Pini Zahavi', 'Gol International', 'pz@golinternational.example.com'),
        ('Rafaela Pimenta', 'One Agency', 'rpimenta@oneagency.example.com'),
        ('Jonathan Barnett', 'CAA Stellar', 'jbarnett@caastellar.example.com'),
        ('Volker Struth', 'Sports360 GmbH', 'vstruth@sports360.example.com'),
        ('Ahmet Bulut', 'Foot & Ball Management', 'abulut@footballmgmt.example.com'),
        ('Mirsad Türkcan', 'Bosphorus Scouting', 'mturkcan@bosphorus.example.com'),
        ('Federico Pastorello', 'P&P Sport Management', 'fpastorello@ppsport.example.com'),
        ('Ali Dursun', 'HCM Sports Management', 'adursun@hcmsports.example.com'),
        ('Frank Trimboli', 'CAA Base Ltd', 'ftrimboli@caabase.example.com')
    ON CONFLICT (contact_email) DO NOTHING;

    SELECT agent_id INTO v_ag1  FROM agent WHERE contact_email = 'jmendes@gestifute.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag2  FROM agent WHERE contact_email = 'pz@golinternational.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag3  FROM agent WHERE contact_email = 'rpimenta@oneagency.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag4  FROM agent WHERE contact_email = 'jbarnett@caastellar.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag5  FROM agent WHERE contact_email = 'vstruth@sports360.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag6  FROM agent WHERE contact_email = 'abulut@footballmgmt.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag7  FROM agent WHERE contact_email = 'mturkcan@bosphorus.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag8  FROM agent WHERE contact_email = 'fpastorello@ppsport.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag9  FROM agent WHERE contact_email = 'adursun@hcmsports.example.com' LIMIT 1;
    SELECT agent_id INTO v_ag10 FROM agent WHERE contact_email = 'ftrimboli@caabase.example.com' LIMIT 1;

    -- 4.4 Players (40+ players across all positions)
    CREATE TEMP TABLE tmp_seed_players (
        first_name VARCHAR, last_name VARCHAR, dob DATE, nationality VARCHAR,
        foot VARCHAR, pos VARCHAR, val NUMERIC, status VARCHAR, cid INT, aid INT,
        salary NUMERIC, buyout NUMERIC
    ) ON COMMIT DROP;

    INSERT INTO tmp_seed_players VALUES
        ('Victor', 'Osimhen', '1998-12-29', 'Nigeria', 'Right', 'Centre-Forward', 75000000, 'Fit', v_gs_id, v_ag2, 185000, 120000000),
        ('Davinson', 'Sánchez', '1996-06-12', 'Colombia', 'Right', 'Centre-Back', 22000000, 'Fit', v_gs_id, v_ag4, 75000, 45000000),
        ('Lucas', 'Torreira', '1996-02-11', 'Uruguay', 'Right', 'Defensive Midfield', 18000000, 'Fit', v_gs_id, v_ag8, 70000, 35000000),
        ('Uğurcan', 'Çakır', '1996-04-05', 'Turkey', 'Right', 'Goalkeeper', 12000000, 'Fit', v_ts_id, v_ag6, 48000, 25000000),
        ('Youssef', 'En-Nesyri', '1997-06-01', 'Morocco', 'Left', 'Centre-Forward', 24000000, 'Fit', v_fb_id, v_ag1, 90000, 45000000),
        ('Ferdi', 'Kadıoğlu', '1999-10-07', 'Turkey', 'Right', 'Left-Back', 30000000, 'Fit', v_fb_id, v_ag7, 72000, 55000000),
        ('Fred', 'Rodrigues', '1993-03-05', 'Brazil', 'Left', 'Central Midfield', 17000000, 'Fit', v_fb_id, v_ag10, 82000, 30000000),
        ('Gedson', 'Fernandes', '1999-01-09', 'Portugal', 'Right', 'Central Midfield', 18500000, 'Fit', v_bjk_id, v_ag1, 55000, 35000000),
        ('Rafa', 'Silva', '1993-05-17', 'Portugal', 'Right', 'Attacking Midfield', 14000000, 'Fit', v_bjk_id, v_ag1, 88000, 25000000),
        ('Pedro', 'Malheiro', '2001-01-21', 'Portugal', 'Right', 'Right-Back', 8500000, 'Fit', v_ts_id, v_ag1, 32000, 18000000),
        ('Martin', 'Ødegaard', '1998-12-17', 'Norway', 'Left', 'Attacking Midfield', 110000000, 'Fit', v_ars_id, v_ag3, 240000, 200000000),
        ('William', 'Saliba', '2001-03-24', 'France', 'Right', 'Centre-Back', 80000000, 'Fit', v_ars_id, v_ag4, 190000, 160000000),
        ('David', 'Raya', '1995-09-15', 'Spain', 'Right', 'Goalkeeper', 40000000, 'Fit', v_ars_id, v_ag10, 110000, 75000000),
        ('Rodri', 'Hernández', '1996-06-22', 'Spain', 'Right', 'Defensive Midfield', 130000000, 'Injured', v_mci_id, v_ag2, 260000, 220000000),
        ('Phil', 'Foden', '2000-05-28', 'England', 'Left', 'Right Winger', 140000000, 'Fit', v_mci_id, v_ag10, 225000, 240000000),
        ('Joško', 'Gvardiol', '2002-01-23', 'Croatia', 'Left', 'Left-Back', 75000000, 'Fit', v_mci_id, v_ag5, 170000, 140000000),
        ('Mohamed', 'Salah', '1992-06-15', 'Egypt', 'Left', 'Right Winger', 55000000, 'Fit', v_liv_id, v_ag2, 350000, 100000000),
        ('Virgil', 'van Dijk', '1991-07-08', 'Netherlands', 'Right', 'Centre-Back', 32000000, 'Fit', v_liv_id, v_ag9, 220000, 60000000),
        ('Trent', 'Alexander-Arnold', '1998-10-07', 'England', 'Right', 'Right-Back', 75000000, 'Fit', v_liv_id, v_ag10, 180000, 130000000),
        ('Cole', 'Palmer', '2002-05-06', 'England', 'Left', 'Attacking Midfield', 130000000, 'Fit', v_che_id, v_ag4, 150000, 220000000),
        ('Moisés', 'Caicedo', '2001-11-02', 'Ecuador', 'Right', 'Defensive Midfield', 80000000, 'Fit', v_che_id, v_ag8, 150000, 150000000),
        ('Kylian', 'Mbappé', '1998-12-20', 'France', 'Right', 'Centre-Forward', 180000000, 'Fit', v_rma_id, v_ag2, 420000, 1000000000),
        ('Jude', 'Bellingham', '2003-06-29', 'England', 'Right', 'Attacking Midfield', 180000000, 'Fit', v_rma_id, v_ag4, 340000, 1000000000),
        ('Vinícius', 'Júnior', '2000-07-12', 'Brazil', 'Right', 'Left Winger', 200000000, 'Fit', v_rma_id, v_ag1, 360000, 1000000000),
        ('Lamine', 'Yamal', '2007-07-13', 'Spain', 'Left', 'Right Winger', 150000000, 'Fit', v_fcb_id, v_ag1, 95000, 1000000000),
        ('Pedri', 'González', '2002-11-25', 'Spain', 'Right', 'Central Midfield', 100000000, 'Fit', v_fcb_id, v_ag9, 175000, 1000000000),
        ('Robert', 'Lewandowski', '1988-08-21', 'Poland', 'Right', 'Centre-Forward', 15000000, 'Fit', v_fcb_id, v_ag2, 310000, 100000000),
        ('Julián', 'Álvarez', '2000-01-31', 'Argentina', 'Right', 'Centre-Forward', 85000000, 'Fit', v_atm_id, v_ag8, 165000, 180000000),
        ('Antoine', 'Griezmann', '1991-03-21', 'France', 'Left', 'Attacking Midfield', 25000000, 'Fit', v_atm_id, v_ag1, 210000, 60000000),
        ('Jamal', 'Musiala', '2003-02-26', 'Germany', 'Right', 'Attacking Midfield', 140000000, 'Fit', v_bay_id, v_ag5, 210000, 250000000),
        ('Harry', 'Kane', '1993-07-28', 'England', 'Right', 'Centre-Forward', 95000000, 'Fit', v_bay_id, v_ag4, 380000, 180000000),
        ('Alphonso', 'Davies', '2000-11-02', 'Canada', 'Left', 'Left-Back', 50000000, 'Fit', v_bay_id, v_ag5, 160000, 110000000),
        ('Gregor', 'Kobel', '1997-12-06', 'Switzerland', 'Right', 'Goalkeeper', 40000000, 'Fit', v_bvb_id, v_ag5, 115000, 80000000),
        ('Karim', 'Adeyemi', '2002-01-18', 'Germany', 'Left', 'Left Winger', 35000000, 'Injured', v_bvb_id, v_ag5, 95000, 75000000),
        ('Florian', 'Wirtz', '2003-05-03', 'Germany', 'Right', 'Attacking Midfield', 140000000, 'Fit', v_lev_id, v_ag5, 145000, 240000000),
        ('Granit', 'Xhaka', '1992-09-27', 'Switzerland', 'Left', 'Defensive Midfield', 20000000, 'Suspended', v_lev_id, v_ag5, 110000, 40000000),
        ('Lautaro', 'Martínez', '1997-08-22', 'Argentina', 'Right', 'Centre-Forward', 100000000, 'Fit', v_int_id, v_ag8, 230000, 180000000),
        ('Hakan', 'Çalhanoğlu', '1994-02-08', 'Turkey', 'Right', 'Defensive Midfield', 40000000, 'Fit', v_int_id, v_ag7, 155000, 80000000),
        ('Rafael', 'Leão', '1999-06-10', 'Portugal', 'Right', 'Left Winger', 75000000, 'Fit', v_mil_id, v_ag1, 140000, 175000000),
        ('Kenan', 'Yıldız', '2005-05-04', 'Turkey', 'Both', 'Left Winger', 45000000, 'Fit', v_juv_id, v_ag7, 75000, 110000000),
        ('Dušan', 'Vlahović', '2000-01-28', 'Serbia', 'Left', 'Centre-Forward', 60000000, 'Fit', v_juv_id, v_ag8, 195000, 120000000);

    FOR p_rec IN SELECT * FROM tmp_seed_players LOOP
        SELECT player_id INTO v_pid
        FROM player
        WHERE first_name = p_rec.first_name AND last_name = p_rec.last_name
        LIMIT 1;

        IF v_pid IS NULL THEN
            INSERT INTO player (
                first_name, last_name, date_of_birth, nationality,
                preferred_foot, primary_position, current_market_value,
                availability_status, club_id
            ) VALUES (
                p_rec.first_name, p_rec.last_name, p_rec.dob, p_rec.nationality,
                p_rec.foot, p_rec.pos, p_rec.val, p_rec.status, p_rec.cid
            )
            RETURNING player_id INTO v_pid;
        END IF;

        -- Ensure active contract exists
        IF NOT EXISTS (SELECT 1 FROM contract WHERE player_id = v_pid AND status = 'Active') THEN
            INSERT INTO contract (player_id, club_id, agent_id, start_date, end_date, weekly_salary, buyout_clause, status)
            VALUES (v_pid, p_rec.cid, p_rec.aid, DATE '2025-07-01', DATE '2029-06-30', p_rec.salary, p_rec.buyout, 'Active');
        END IF;
    END LOOP;

    -- 4.5 Value History (ensure 5 chronological snapshots per player, latest matches player.current_market_value)
    FOR p_rec IN SELECT player_id, current_market_value FROM player LOOP
        SELECT COUNT(*) INTO v_cnt FROM value_history WHERE player_id = p_rec.player_id;
        IF v_cnt < 4 THEN
            v_base_val := GREATEST(p_rec.current_market_value, 1000000);
            INSERT INTO value_history (player_id, valuation_date, market_value) VALUES
                (p_rec.player_id, DATE '2024-06-01', ROUND(v_base_val * 0.65, -4)),
                (p_rec.player_id, DATE '2024-12-01', ROUND(v_base_val * 0.78, -4)),
                (p_rec.player_id, DATE '2025-06-01', ROUND(v_base_val * 0.88, -4)),
                (p_rec.player_id, DATE '2025-12-01', ROUND(v_base_val * 0.95, -4)),
                (p_rec.player_id, DATE '2026-06-01', p_rec.current_market_value);
        END IF;
    END LOOP;

    -- 4.6 Historical Transfers (only seed if transfer table has < 20 rows)
    SELECT COUNT(*) INTO v_cnt FROM transfer;
    IF v_cnt < 20 THEN
        INSERT INTO transfer (player_id, from_club_id, to_club_id, transfer_fee, transfer_date, contract_type)
        SELECT p.player_id, fc.club_id, tc.club_id, d.fee, d.tdate, d.ctype
        FROM (VALUES
            ('Victor', 'Osimhen', 'AC Milan', 'Galatasaray SK', 75000000::numeric, DATE '2025-07-15', 'Permanent'),
            ('Kylian', 'Mbappé', NULL, 'Real Madrid CF', 0::numeric, DATE '2024-07-01', 'Free Transfer'),
            ('Jude', 'Bellingham', 'Borussia Dortmund', 'Real Madrid CF', 103000000::numeric, DATE '2023-07-01', 'Permanent'),
            ('Harry', 'Kane', 'Chelsea FC', 'FC Bayern Munich', 95000000::numeric, DATE '2023-08-12', 'Permanent'),
            ('Julián', 'Álvarez', 'Manchester City FC', 'Atlético Madrid', 75000000::numeric, DATE '2024-08-12', 'Permanent'),
            ('Declan', 'Rice', NULL, 'Arsenal FC', 0::numeric, DATE '2023-07-15', 'Free Transfer'),
            ('Moisés', 'Caicedo', 'Liverpool FC', 'Chelsea FC', 116000000::numeric, DATE '2023-08-14', 'Permanent'),
            ('Joško', 'Gvardiol', 'Bayer 04 Leverkusen', 'Manchester City FC', 90000000::numeric, DATE '2023-08-05', 'Permanent'),
            ('Arda', 'Güler', 'Fenerbahçe SK', 'Real Madrid CF', 20000000::numeric, DATE '2023-07-06', 'Permanent'),
            ('Erling', 'Haaland', 'Borussia Dortmund', 'Manchester City FC', 60000000::numeric, DATE '2022-07-01', 'Permanent'),
            ('Hakan', 'Çalhanoğlu', 'AC Milan', 'Inter Milan', 0::numeric, DATE '2021-07-01', 'Free Transfer'),
            ('Youssef', 'En-Nesyri', 'Atlético Madrid', 'Fenerbahçe SK', 19500000::numeric, DATE '2024-07-24', 'Permanent'),
            ('Davinson', 'Sánchez', 'Chelsea FC', 'Galatasaray SK', 9500000::numeric, DATE '2023-09-04', 'Permanent'),
            ('Lucas', 'Torreira', 'Arsenal FC', 'Galatasaray SK', 6000000::numeric, DATE '2022-08-08', 'Permanent'),
            ('Fred', 'Rodrigues', 'Manchester City FC', 'Fenerbahçe SK', 9740000::numeric, DATE '2023-08-13', 'Permanent'),
            ('Gedson', 'Fernandes', 'Galatasaray SK', 'Beşiktaş JK', 6000000::numeric, DATE '2022-07-01', 'Permanent'),
            ('Rafa', 'Silva', NULL, 'Beşiktaş JK', 0::numeric, DATE '2024-07-01', 'Free Transfer'),
            ('Granit', 'Xhaka', 'Arsenal FC', 'Bayer 04 Leverkusen', 15000000::numeric, DATE '2023-07-06', 'Permanent'),
            ('Cole', 'Palmer', 'Manchester City FC', 'Chelsea FC', 47000000::numeric, DATE '2023-09-01', 'Permanent'),
            ('David', 'Raya', 'FC Barcelona', 'Arsenal FC', 31900000::numeric, DATE '2024-07-04', 'Permanent'),
            ('Karim', 'Adeyemi', 'Bayer 04 Leverkusen', 'Borussia Dortmund', 30000000::numeric, DATE '2022-07-01', 'Permanent'),
            ('Pedro', 'Malheiro', 'Beşiktaş JK', 'Trabzonspor', 2000000::numeric, DATE '2024-07-23', 'Loan'),
            ('Kenan', 'Yıldız', 'FC Bayern Munich', 'Juventus FC', 0::numeric, DATE '2022-07-12', 'Free Transfer'),
            ('Dušan', 'Vlahović', 'Inter Milan', 'Juventus FC', 83500000::numeric, DATE '2022-01-28', 'Permanent'),
            ('Mauro', 'Icardi', 'Inter Milan', 'Galatasaray SK', 10000000::numeric, DATE '2023-07-28', 'Permanent')
        ) AS d(fn, ln, fclub, tclub, fee, tdate, ctype)
        JOIN player p ON p.first_name = d.fn AND p.last_name = d.ln
        LEFT JOIN club fc ON fc.name = d.fclub
        JOIN club tc ON tc.name = d.tclub;
    END IF;

    -- 4.7 Matches (25+ played and upcoming matches across all 5 leagues)
    SELECT COUNT(*) INTO v_cnt FROM match;
    IF v_cnt < 20 THEN
        INSERT INTO match (league_id, home_club_id, away_club_id, match_date, home_score, away_score, stadium)
        VALUES
            (v_super_lig_id, v_gs_id,  v_fb_id,  TIMESTAMP '2026-09-20 20:00:00', 2, 1, 'RAMS Park'),
            (v_super_lig_id, v_bjk_id, v_ts_id,  TIMESTAMP '2026-09-21 19:00:00', 3, 1, 'Tüpraş Stadyumu'),
            (v_super_lig_id, v_fb_id,  v_bjk_id, TIMESTAMP '2026-10-05 20:00:00', 2, 2, 'Ülker Stadyumu'),
            (v_super_lig_id, v_ts_id,  v_gs_id,  TIMESTAMP '2026-10-19 19:00:00', 0, 3, 'Papara Park'),
            (v_super_lig_id, v_gs_id,  v_bjk_id, TIMESTAMP '2026-11-02 20:00:00', 2, 0, 'RAMS Park'),
            (v_super_lig_id, v_fb_id,  v_ts_id,  TIMESTAMP '2026-12-20 19:00:00', NULL, NULL, 'Ülker Stadyumu'),

            (v_premier_id, v_ars_id, v_mci_id, TIMESTAMP '2026-09-22 17:30:00', 2, 2, 'Emirates Stadium'),
            (v_premier_id, v_liv_id, v_che_id, TIMESTAMP '2026-10-04 16:30:00', 2, 1, 'Anfield'),
            (v_premier_id, v_mci_id, v_liv_id, TIMESTAMP '2026-10-25 17:30:00', 1, 2, 'Etihad Stadium'),
            (v_premier_id, v_che_id, v_ars_id, TIMESTAMP '2026-11-08 17:30:00', 1, 1, 'Stamford Bridge'),
            (v_premier_id, v_ars_id, v_liv_id, TIMESTAMP '2026-11-22 16:30:00', 3, 1, 'Emirates Stadium'),
            (v_premier_id, v_mci_id, v_che_id, TIMESTAMP '2026-12-26 17:30:00', NULL, NULL, 'Etihad Stadium'),

            (v_laliga_id, v_rma_id, v_fcb_id, TIMESTAMP '2026-10-26 21:00:00', 3, 2, 'Santiago Bernabéu'),
            (v_laliga_id, v_atm_id, v_rma_id, TIMESTAMP '2026-09-29 21:00:00', 1, 1, 'Cívitas Metropolitano'),
            (v_laliga_id, v_fcb_id, v_atm_id, TIMESTAMP '2026-11-10 21:00:00', 2, 0, 'Spotify Camp Nou'),
            (v_laliga_id, v_fcb_id, v_rma_id, TIMESTAMP '2026-12-22 21:00:00', NULL, NULL, 'Spotify Camp Nou'),

            (v_bundes_id, v_bay_id, v_bvb_id, TIMESTAMP '2026-10-18 18:30:00', 4, 2, 'Allianz Arena'),
            (v_bundes_id, v_lev_id, v_bay_id, TIMESTAMP '2026-09-28 18:30:00', 1, 1, 'BayArena'),
            (v_bundes_id, v_bvb_id, v_lev_id, TIMESTAMP '2026-11-09 18:30:00', 1, 3, 'Signal Iduna Park'),
            (v_bundes_id, v_bay_id, v_lev_id, TIMESTAMP '2026-12-21 18:30:00', NULL, NULL, 'Allianz Arena'),

            (v_seriea_id, v_int_id, v_mil_id, TIMESTAMP '2026-09-22 20:45:00', 2, 1, 'San Siro'),
            (v_seriea_id, v_juv_id, v_int_id, TIMESTAMP '2026-10-27 20:45:00', 2, 2, 'Allianz Stadium'),
            (v_seriea_id, v_mil_id, v_juv_id, TIMESTAMP '2026-11-23 20:45:00', 0, 1, 'San Siro'),
            (v_seriea_id, v_int_id, v_juv_id, TIMESTAMP '2026-12-28 20:45:00', NULL, NULL, 'San Siro');
    END IF;

    -- 4.8 Player Match Stats for played matches
    FOR m_rec IN
        SELECT match_id, home_club_id, away_club_id
        FROM match
        WHERE home_score IS NOT NULL AND away_score IS NOT NULL
    LOOP
        FOR p_rec IN
            SELECT player_id, club_id, primary_position
            FROM player
            WHERE club_id IN (m_rec.home_club_id, m_rec.away_club_id)
        LOOP
            INSERT INTO player_match_stat (match_id, player_id, minutes_played, goals, assists, yellow_cards, red_cards, rating)
            VALUES (
                m_rec.match_id,
                p_rec.player_id,
                CASE WHEN p_rec.player_id % 5 = 0 THEN 74 ELSE 90 END,
                CASE
                    WHEN p_rec.primary_position IN ('Centre-Forward', 'Left Winger', 'Right Winger') AND (p_rec.player_id + m_rec.match_id) % 2 = 0 THEN 1
                    ELSE 0
                END,
                CASE
                    WHEN p_rec.primary_position IN ('Attacking Midfield', 'Central Midfield', 'Left Winger', 'Right Winger') AND (p_rec.player_id + m_rec.match_id) % 3 = 0 THEN 1
                    ELSE 0
                END,
                CASE WHEN (p_rec.player_id + m_rec.match_id) % 6 = 0 THEN 1 ELSE 0 END,
                0,
                ROUND((6.6 + ((p_rec.player_id * 7 + m_rec.match_id * 3) % 24) / 10.0)::numeric, 1)
            )
            ON CONFLICT (match_id, player_id) DO NOTHING;
        END LOOP;
    END LOOP;

    -- 4.9 Injury History
    SELECT COUNT(*) INTO v_cnt FROM injury_history;
    IF v_cnt < 5 THEN
        INSERT INTO injury_history (player_id, injury_type, start_date, expected_return_date)
        SELECT p.player_id, d.itype, d.sdate, d.edate
        FROM (VALUES
            ('Rodri', 'Hernández', 'ACL Knee Ligament', DATE '2026-10-01', DATE '2027-04-15'),
            ('Karim', 'Adeyemi', 'Hamstring Strain', DATE '2026-11-18', DATE '2026-12-28'),
            ('Mauro', 'Icardi', 'Meniscus Irritation', DATE '2026-08-10', DATE '2026-09-12'),
            ('Pedri', 'González', 'Quadriceps Tear', DATE '2026-02-01', DATE '2026-03-10'),
            ('Bukayo', 'Saka', 'Ankle Sprain', DATE '2026-04-02', DATE '2026-04-25')
        ) AS d(fn, ln, itype, sdate, edate)
        JOIN player p ON p.first_name = d.fn AND p.last_name = d.ln;
    END IF;
END $$;
