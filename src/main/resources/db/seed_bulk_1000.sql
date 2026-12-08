-- ============================================================================
-- Transfermarkt DB — Idempotent Bulk High-Volume Seed Script (PostgreSQL 19)
-- Populates 8+ leagues, 40+ clubs, 25+ agents, 1,050+ players, contracts,
-- ~4,200 value_history rows, 300+ transfers, 200+ matches, ~2,500 stats,
-- and 150+ injury_history records in < 2 seconds using set-based generate_series.
-- ============================================================================

DO $$
DECLARE
    v_player_count   INT;
    v_transfer_count INT;
    v_match_count    INT;
    v_stat_count     INT;
    v_injury_count   INT;
BEGIN
    -- 1. Ensure at least 8 realistic leagues exist
    INSERT INTO league (name, country, tier, season)
    SELECT v.name, v.country, v.tier, v.season
    FROM (VALUES
        ('Premier League',  'England',     1, '2026/2027'),
        ('La Liga',         'Spain',       1, '2026/2027'),
        ('Bundesliga',      'Germany',     1, '2026/2027'),
        ('Serie A',         'Italy',       1, '2026/2027'),
        ('Ligue 1',         'France',      1, '2026/2027'),
        ('Süper Lig',       'Turkey',      1, '2026/2027'),
        ('Eredivisie',      'Netherlands', 1, '2026/2027'),
        ('Liga Portugal',   'Portugal',    1, '2026/2027')
    ) AS v(name, country, tier, season)
    WHERE NOT EXISTS (
        SELECT 1 FROM league l WHERE l.name = v.name AND l.season = v.season
    );

    -- 2. Ensure at least 40 realistic European & Turkish clubs exist
    INSERT INTO club (name, foundation_year, country, stadium_name, budget, league_id)
    SELECT
        v.name,
        v.foundation_year,
        v.country,
        v.stadium_name,
        v.budget,
        (SELECT l.league_id FROM league l WHERE l.name = v.league_name ORDER BY l.league_id LIMIT 1)
    FROM (VALUES
        ('Arsenal FC',             1886, 'England',     'Emirates Stadium',           185000000::numeric, 'Premier League'),
        ('Manchester City',        1880, 'England',     'Etihad Stadium',             240000000::numeric, 'Premier League'),
        ('Liverpool FC',           1892, 'England',     'Anfield',                    175000000::numeric, 'Premier League'),
        ('Chelsea FC',             1905, 'England',     'Stamford Bridge',            190000000::numeric, 'Premier League'),
        ('Manchester United',      1878, 'England',     'Old Trafford',               165000000::numeric, 'Premier League'),
        ('Tottenham Hotspur',      1882, 'England',     'Tottenham Hotspur Stadium',  140000000::numeric, 'Premier League'),
        ('Newcastle United',       1892, 'England',     'St James'' Park',            130000000::numeric, 'Premier League'),
        ('Aston Villa',            1874, 'England',     'Villa Park',                  95000000::numeric, 'Premier League'),
        ('Real Madrid',            1902, 'Spain',       'Santiago Bernabéu',          260000000::numeric, 'La Liga'),
        ('FC Barcelona',           1899, 'Spain',       'Spotify Camp Nou',           160000000::numeric, 'La Liga'),
        ('Atlético Madrid',        1903, 'Spain',       'Cívitas Metropolitano',      125000000::numeric, 'La Liga'),
        ('Athletic Bilbao',        1898, 'Spain',       'San Mamés',                   75000000::numeric, 'La Liga'),
        ('Real Sociedad',          1909, 'Spain',       'Reale Arena',                 70000000::numeric, 'La Liga'),
        ('Villarreal CF',          1923, 'Spain',       'Estadio de la Cerámica',      68000000::numeric, 'La Liga'),
        ('Bayern Munich',          1900, 'Germany',     'Allianz Arena',              220000000::numeric, 'Bundesliga'),
        ('Borussia Dortmund',      1909, 'Germany',     'Signal Iduna Park',          135000000::numeric, 'Bundesliga'),
        ('Bayer Leverkusen',       1904, 'Germany',     'BayArena',                   120000000::numeric, 'Bundesliga'),
        ('RB Leipzig',             2009, 'Germany',     'Red Bull Arena',             115000000::numeric, 'Bundesliga'),
        ('Eintracht Frankfurt',    1899, 'Germany',     'Deutsche Bank Park',          78000000::numeric, 'Bundesliga'),
        ('Inter Milan',            1908, 'Italy',       'San Siro',                   145000000::numeric, 'Serie A'),
        ('AC Milan',               1899, 'Italy',       'San Siro',                   130000000::numeric, 'Serie A'),
        ('Juventus FC',            1897, 'Italy',       'Allianz Stadium',            140000000::numeric, 'Serie A'),
        ('SSC Napoli',             1926, 'Italy',       'Stadio Diego Armando Maradona',110000000::numeric,'Serie A'),
        ('AS Roma',                1927, 'Italy',       'Stadio Olimpico',             85000000::numeric, 'Serie A'),
        ('Atalanta BC',            1907, 'Italy',       'Gewiss Stadium',              82000000::numeric, 'Serie A'),
        ('Paris Saint-Germain',    1970, 'France',      'Parc des Princes',           250000000::numeric, 'Ligue 1'),
        ('Olympique de Marseille', 1899, 'France',      'Stade Vélodrome',             88000000::numeric, 'Ligue 1'),
        ('AS Monaco',              1924, 'France',      'Stade Louis II',              92000000::numeric, 'Ligue 1'),
        ('Olympique Lyonnais',     1950, 'France',      'Groupama Stadium',            76000000::numeric, 'Ligue 1'),
        ('Galatasaray SK',         1905, 'Turkey',      'RAMS Park',                   72000000::numeric, 'Süper Lig'),
        ('Fenerbahçe SK',          1907, 'Turkey',      'Ülker Stadyumu',              70000000::numeric, 'Süper Lig'),
        ('Beşiktaş JK',            1903, 'Turkey',      'Tüpraş Stadyumu',             55000000::numeric, 'Süper Lig'),
        ('Trabzonspor',            1967, 'Turkey',      'Papara Park',                 42000000::numeric, 'Süper Lig'),
        ('İstanbul Başakşehir',    1990, 'Turkey',      'Başakşehir Fatih Terim',      32000000::numeric, 'Süper Lig'),
        ('Ajax Amsterdam',         1900, 'Netherlands', 'Johan Cruyff Arena',          85000000::numeric, 'Eredivisie'),
        ('PSV Eindhoven',          1913, 'Netherlands', 'Philips Stadion',             78000000::numeric, 'Eredivisie'),
        ('Feyenoord Rotterdam',    1908, 'Netherlands', 'De Kuip',                     64000000::numeric, 'Eredivisie'),
        ('SL Benfica',             1904, 'Portugal',    'Estádio da Luz',              95000000::numeric, 'Liga Portugal'),
        ('FC Porto',               1893, 'Portugal',    'Estádio do Dragão',           80000000::numeric, 'Liga Portugal'),
        ('Sporting CP',            1906, 'Portugal',    'Estádio José Alvalade',       84000000::numeric, 'Liga Portugal')
    ) AS v(name, foundation_year, country, stadium_name, budget, league_name)
    WHERE NOT EXISTS (
        SELECT 1 FROM club c WHERE c.name = v.name
    );

    -- 3. Ensure at least 25 licensed FIFA agents exist
    INSERT INTO agent (name, agency_name, contact_email)
    VALUES
        ('Jorge Mendes',        'Gestifute',                 'j.mendes@gestifute.pt'),
        ('Mino Raiola Jr.',     'Team Raiola',               'office@teamraiola.eu'),
        ('Jonathan Barnett',    'CAA Stellar',               'j.barnett@caastellar.com'),
        ('Pini Zahavi',         'Gol International',         'pini@golintl.com'),
        ('Volker Struth',       'Sports360 GmbH',            'v.struth@sports360.de'),
        ('Moussa Sissoko',      'YS Management',             'm.sissoko@ysmanagement.fr'),
        ('Ahmet Bulut',         'Foot & Ball',               'ahmet.bulut@footandball.tr'),
        ('Mirsad Türkcan',      'Bosphorus Sports',          'mirsad@bosphorussports.tr'),
        ('Federico Pastorello', 'P&P Sport Management',      'f.pastorello@ppsport.it'),
        ('Alessandro Lucci',    'World Soccer Agency',       'a.lucci@wsa.it'),
        ('Arturo Canales',      'AC Talent',                 'arturo@actalent.es'),
        ('Pere Guardiola',      'Media Base Sports',         'pere@mediabasesports.es'),
        ('Kia Joorabchian',     'Sports Invest UK',          'kia@sportsinvest.co.uk'),
        ('David Manasseh',      'CAA Stellar UK',            'd.manasseh@caastellar.co.uk'),
        ('Sascha Breese',       'ROGON Sportmanagement',     's.breese@rogon.de'),
        ('Roger Wittmann',      'ROGON Group',               'r.wittmann@rogon.de'),
        ('Kees Vos',            'SEG Football',              'k.vos@segfootball.nl'),
        ('Alex Kroes',          'SEG International',         'a.kroes@segfootball.nl'),
        ('Miguel Pinho',        'MRP.Positionumber',         'm.pinho@mrp.pt'),
        ('Pedro Marques',       'ProEleven',                 'p.marques@proeleven.pt'),
        ('Batur Altıparmak',    'Foot & Ball TR',            'batur@footandball.tr'),
        ('Cenk Melih Yazıcı',   'CMY Sports',                'cm.yazici@cmysports.tr'),
        ('Meïssa Ndiaye',       'Sport Cover',               'meissa@sportcover.fr'),
        ('Frank Trimboli',      'CAA Base',                  'f.trimboli@caabase.com'),
        ('Giuliano Bertolucci', 'Bertolucci Sports',         'g.bertolucci@bertolucci.br')
    ON CONFLICT (contact_email) DO NOTHING;

    -- 4. Generate 1,050 realistic players (only if total players < 1,050)
    SELECT COUNT(*) INTO v_player_count FROM player;
    IF v_player_count < 1050 THEN
        WITH club_arr AS (
            SELECT ARRAY_AGG(club_id ORDER BY club_id) AS ids FROM club
        ),
        params AS (
            SELECT
                ARRAY[
                    'Arda','Kerem','Barış','Ferdi','Hakan','Orkun','Kenan','Semih','İrfan','Yunus',
                    'Lucas','Mateo','Luka','Jude','Kylian','Vinícius','Rodrygo','Federico','Pedri','Gavi',
                    'Florian','Jamal','Joshua','Kai','Bukayo','Declan','Cole','Phil','Martin','William',
                    'Gabriel','Rafael','Bruno','Diogo','João','Vitinha','Gonçalo','Lautaro','Nicolò','Alessandro',
                    'Matteo','Lorenzo','Gianluca','Khvicha','Victor','Erling','Alexander','Tijjani','Xavi','Frenkie',
                    'Eduardo','Aurélien','Ousmane','Bradley','Désiré','Warren','Achraf','Brahim','Takefusa','Kaoru'
                ] AS first_names,
                ARRAY[
                    'Güler','Aktürkoğlu','Yılmaz','Kadıoğlu','Çalhanoğlu','Kökçü','Yıldız','Kılıçsoy','Kahveci','Akgün',
                    'Silva','Martínez','Modrić','Bellingham','Mbappé','Júnior','Goes','Valverde','González','Páez',
                    'Wirtz','Musiala','Kimmich','Havertz','Saka','Rice','Palmer','Foden','Ødegaard','Saliba',
                    'Magalhães','Leão','Fernandes','Jota','Neves','Ferreira','Ramos','Barella','Bastoni','Tonali',
                    'Reteğui','Pellegrini','Scamacca','Kvaratskhelia','Osimhen','Haaland','Isak','Reijnders','Simons','de Jong',
                    'Camavinga','Tchouaméni','Dembélé','Barcola','Doué','Zaïre-Emery','Hakimi','Díaz','Kubo','Mitoma'
                ] AS last_names,
                ARRAY[
                    'Turkey','Spain','England','Germany','France','Italy','Portugal','Netherlands',
                    'Brazil','Argentina','Belgium','Croatia','Norway','Sweden','Morocco','Japan'
                ] AS nationalities,
                ARRAY[
                    'Goalkeeper','Centre-Back','Left-Back','Right-Back','Defensive Midfield',
                    'Central Midfield','Attacking Midfield','Left Winger','Right Winger','Centre-Forward'
                ] AS positions,
                ARRAY['Right','Right','Right','Left','Both'] AS feet,
                ids AS club_ids
            FROM club_arr
        ),
        gen AS (
            SELECT
                gs AS idx,
                p.first_names[1 + ((gs * 7 + (gs / 13)) % array_length(p.first_names, 1))] AS first_name,
                p.last_names[1 + ((gs * 11 + (gs / 7)) % array_length(p.last_names, 1))] AS last_name,
                -- Ages roughly 17 to 36 relative to 2026-12-09
                (DATE '1990-01-01' + ((gs * 137) % 7000)::int)::date AS dob,
                p.nationalities[1 + ((gs * 5) % array_length(p.nationalities, 1))] AS nationality,
                p.feet[1 + (gs % array_length(p.feet, 1))] AS foot,
                p.positions[1 + (gs % array_length(p.positions, 1))] AS pos,
                -- Realistic market value €250,000 to €150,000,000 skewed toward €1M-€45M
                CASE
                    WHEN gs % 50 = 0 THEN (80000000 + ((gs * 1000000) % 70000000))::numeric
                    WHEN gs % 10 = 0 THEN (30000000 + ((gs * 500000) % 45000000))::numeric
                    WHEN gs % 3 = 0  THEN (5000000  + ((gs * 500000) % 25000000))::numeric
                    ELSE (250000 + ((gs * 250000) % 4750000))::numeric
                END AS market_val,
                CASE
                    WHEN gs % 20 = 0 THEN NULL -- ~5% Free Agents
                    ELSE p.club_ids[1 + (gs % array_length(p.club_ids, 1))]
                END AS club_id
            FROM generate_series(1, 1050 - v_player_count) AS gs
            CROSS JOIN params p
        )
        INSERT INTO player (
            first_name, last_name, date_of_birth, nationality,
            preferred_foot, primary_position, current_market_value,
            availability_status, club_id
        )
        SELECT
            first_name,
            last_name,
            dob,
            nationality,
            foot,
            pos,
            market_val,
            'Fit',
            club_id
        FROM gen;
    END IF;

    -- 5. Insert 1 Active contract for every club-assigned player lacking an Active contract
    --    Ensures start_date >= date_of_birth + 16 years (satisfies trg_check_contract_age)
    WITH agent_arr AS (
        SELECT ARRAY_AGG(agent_id ORDER BY agent_id) AS ids FROM agent
    )
    INSERT INTO contract (
        player_id, club_id, agent_id, start_date, end_date,
        weekly_salary, buyout_clause, status
    )
    SELECT
        p.player_id,
        p.club_id,
        aa.ids[1 + (p.player_id::int % array_length(aa.ids, 1))],
        GREATEST(DATE '2024-07-01', (p.date_of_birth + INTERVAL '16 years')::date),
        GREATEST(DATE '2024-07-01', (p.date_of_birth + INTERVAL '16 years')::date) + INTERVAL '4 years',
        ROUND(GREATEST(2000, p.current_market_value / 250.0), 0),
        ROUND(p.current_market_value * 1.8, 0),
        'Active'
    FROM player p
    CROSS JOIN agent_arr aa
    WHERE p.club_id IS NOT NULL
      AND NOT EXISTS (
          SELECT 1 FROM contract c WHERE c.player_id = p.player_id AND c.status = 'Active'
      );

    -- 6. Insert 4 chronological value_history snapshots per player (only for players with < 4 rows)
    --    Chronological order ensures trg_sync_market_value ends on the latest realistic value.
    INSERT INTO value_history (player_id, valuation_date, market_value)
    SELECT
        p.player_id,
        v.val_date,
        ROUND(GREATEST(250000, p.current_market_value * v.factor) / 50000.0) * 50000.0
    FROM player p
    CROSS JOIN (VALUES
        (DATE '2024-06-01', 0.72::numeric),
        (DATE '2025-01-01', 0.82::numeric),
        (DATE '2025-10-01', 0.91::numeric),
        (DATE '2026-06-01', 1.00::numeric)
    ) AS v(val_date, factor)
    WHERE NOT EXISTS (
        SELECT 1 FROM value_history vh
        WHERE vh.player_id = p.player_id AND vh.valuation_date = v.val_date
    )
    ORDER BY p.player_id, v.val_date;

    -- 7. Insert 300 historical transfers between distinct clubs (only if transfer count < 300)
    SELECT COUNT(*) INTO v_transfer_count FROM transfer;
    IF v_transfer_count < 300 THEN
        WITH p_arr AS (SELECT ARRAY_AGG(player_id ORDER BY player_id) AS ids FROM player),
             c_arr AS (SELECT ARRAY_AGG(club_id ORDER BY club_id) AS ids FROM club),
             types AS (SELECT ARRAY['Permanent','Permanent','Permanent','Loan','Free Transfer'] AS arr)
        INSERT INTO transfer (player_id, from_club_id, to_club_id, transfer_fee, transfer_date, contract_type)
        SELECT
            pa.ids[1 + ((gs * 13) % array_length(pa.ids, 1))],
            ca.ids[1 + (gs % array_length(ca.ids, 1))],
            ca.ids[1 + ((gs + 1 + (gs % 5)) % array_length(ca.ids, 1))],
            CASE
                WHEN t.arr[1 + (gs % 5)] = 'Free Transfer' THEN 0::numeric
                WHEN t.arr[1 + (gs % 5)] = 'Loan' THEN (500000 + (gs * 100000) % 5000000)::numeric
                ELSE (1500000 + (gs * 750000) % 65000000)::numeric
            END,
            (DATE '2023-07-01' + ((gs * 4) % 1200))::date,
            t.arr[1 + (gs % 5)]
        FROM generate_series(1, 300 - v_transfer_count) AS gs
        CROSS JOIN p_arr pa
        CROSS JOIN c_arr ca
        CROSS JOIN types t;
    END IF;

    -- 8. Insert 200 match fixtures within the same league (home_club_id <> away_club_id)
    SELECT COUNT(*) INTO v_match_count FROM match;
    IF v_match_count < 200 THEN
        WITH league_clubs AS (
            SELECT
                league_id,
                ARRAY_AGG(club_id ORDER BY club_id) AS club_ids,
                ARRAY_AGG(COALESCE(stadium_name, 'National Stadium') ORDER BY club_id) AS stadiums
            FROM club
            GROUP BY league_id
            HAVING COUNT(*) >= 2
        ),
        lc_arr AS (
            SELECT ARRAY_AGG(league_id ORDER BY league_id) AS lids FROM league_clubs
        ),
        pairs AS (
            SELECT
                gs,
                lc.league_id,
                1 + (gs % array_length(lc.club_ids, 1)) AS home_idx,
                1 + ((gs + 1 + (gs / array_length(lc.club_ids, 1))) % array_length(lc.club_ids, 1)) AS away_idx,
                lc.club_ids,
                lc.stadiums
            FROM generate_series(1, 200 - v_match_count) AS gs
            CROSS JOIN lc_arr la
            JOIN league_clubs lc ON lc.league_id = la.lids[1 + (gs % array_length(la.lids, 1))]
        )
        INSERT INTO match (league_id, home_club_id, away_club_id, match_date, home_score, away_score, stadium)
        SELECT
            league_id,
            club_ids[home_idx],
            CASE
                WHEN home_idx = away_idx THEN club_ids[1 + (home_idx % array_length(club_ids, 1))]
                ELSE club_ids[away_idx]
            END,
            (TIMESTAMP '2026-08-15 19:00:00' + (gs || ' days')::interval),
            (gs * 3) % 5,
            (gs * 2 + 1) % 4,
            stadiums[home_idx]
        FROM pairs;
    END IF;

    -- 9. Insert ~2,500 player_match_stat rows (ON CONFLICT DO NOTHING)
    SELECT COUNT(*) INTO v_stat_count FROM player_match_stat;
    IF v_stat_count < 2500 THEN
        WITH m_arr AS (SELECT ARRAY_AGG(match_id ORDER BY match_id) AS ids FROM match),
             p_arr AS (SELECT ARRAY_AGG(player_id ORDER BY player_id) AS ids FROM player)
        INSERT INTO player_match_stat (
            match_id, player_id, minutes_played, goals, assists, yellow_cards, red_cards, rating
        )
        SELECT
            ma.ids[1 + ((gs * 7) % array_length(ma.ids, 1))],
            pa.ids[1 + ((gs * 17 + (gs / 11)) % array_length(pa.ids, 1))],
            45 + (gs % 46),
            CASE WHEN gs % 6 = 0 THEN 1 WHEN gs % 23 = 0 THEN 2 ELSE 0 END,
            CASE WHEN gs % 7 = 0 THEN 1 ELSE 0 END,
            CASE WHEN gs % 9 = 0 THEN 1 ELSE 0 END,
            CASE WHEN gs % 45 = 0 THEN 1 ELSE 0 END,
            ROUND((5.8 + ((gs * 13) % 38) * 0.1)::numeric, 1)
        FROM generate_series(1, 3000) AS gs
        CROSS JOIN m_arr ma
        CROSS JOIN p_arr pa
        ON CONFLICT (match_id, player_id) DO NOTHING;
    END IF;

    -- 10. Insert 150 injury_history records (mix of past recovered & active injuries)
    SELECT COUNT(*) INTO v_injury_count FROM injury_history;
    IF v_injury_count < 150 THEN
        WITH p_arr AS (SELECT ARRAY_AGG(player_id ORDER BY player_id) AS ids FROM player),
             inj_types AS (
                 SELECT ARRAY[
                     'Hamstring Strain','Ankle Sprain','Knee Contusion','Groin Strain',
                     'Calf Muscle Tear','Shoulder Dislocation','ACL Tear','Muscle Fatigue'
                 ] AS arr
             )
        INSERT INTO injury_history (player_id, injury_type, start_date, expected_return_date)
        SELECT
            pa.ids[1 + ((gs * 19) % array_length(pa.ids, 1))],
            it.arr[1 + (gs % array_length(it.arr, 1))],
            CASE
                WHEN gs % 4 = 0 THEN (CURRENT_DATE - ((gs % 14) + 1))::date  -- active injury
                ELSE (DATE '2025-02-01' + (gs * 2))::date                   -- past recovered injury
            END,
            CASE
                WHEN gs % 4 = 0 THEN (CURRENT_DATE + ((gs % 28) + 7))::date
                ELSE (DATE '2025-02-01' + (gs * 2) + 21)::date
            END
        FROM generate_series(1, 150 - v_injury_count) AS gs
        CROSS JOIN p_arr pa
        CROSS JOIN inj_types it;
    END IF;
END $$;

-- Verification: Row counts for all 10 domain tables
SELECT 'league'            AS table_name, COUNT(*) AS row_count FROM league
UNION ALL SELECT 'club',              COUNT(*) FROM club
UNION ALL SELECT 'agent',             COUNT(*) FROM agent
UNION ALL SELECT 'player',            COUNT(*) FROM player
UNION ALL SELECT 'contract',          COUNT(*) FROM contract
UNION ALL SELECT 'transfer',          COUNT(*) FROM transfer
UNION ALL SELECT 'match',             COUNT(*) FROM match
UNION ALL SELECT 'player_match_stat', COUNT(*) FROM player_match_stat
UNION ALL SELECT 'injury_history',    COUNT(*) FROM injury_history
UNION ALL SELECT 'value_history',     COUNT(*) FROM value_history
ORDER BY table_name;
