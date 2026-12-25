INSERT INTO teams VALUES ('reef','Coral Reef Comets'), ('ridge','Silver Ridge Kites');
INSERT INTO matches(id, overs) VALUES ('demo',20);
INSERT INTO match_cycles VALUES ('demo',1);
INSERT INTO innings VALUES ('demo',1,1,'reef'), ('demo',1,2,'ridge');

WITH squad(team, names) AS (VALUES
    ('reef', ARRAY['Adi Veyan','Kavi Vann','Esha Merin','Siva Arul','Reya Varin','Hari Venil',
                   'Nila Som','Devi Kiran','Navi Karun','Aran Sur','Mira Valan']),
    ('ridge', ARRAY['Ravi Orin','Zara Kavin','Arin Vela','Tara Miran','Neil Selvan','Daya Roan',
                    'Reva Kunal','Sami Nirav','Lina Saran','Vinu Rey','Kiran Malar'])
)
INSERT INTO players
SELECT team || '-' || n, names[n],
       CASE WHEN n = 2 THEN 'KEEPER' WHEN n <= 5 THEN 'BATTER'
            WHEN n <= 7 THEN 'ALL_ROUNDER' ELSE 'BOWLER' END
FROM squad CROSS JOIN generate_series(1,11) AS n;

INSERT INTO playing_xi
SELECT 'demo',1,team,n,team || '-' || n
FROM innings CROSS JOIN generate_series(1,11) AS n WHERE match_id='demo';
