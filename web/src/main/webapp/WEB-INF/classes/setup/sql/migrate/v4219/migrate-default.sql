UPDATE Settings SET value='4.2.19' WHERE name='system/platform/version';
UPDATE Settings SET value='SNAPSHOT' WHERE name='system/platform/subVersion';

-- Fix the Dutch watch list selection label. Only update the label if it still has the original text.
UPDATE SelectionsDes SET label = 'Volglijst' WHERE iddes = 1 AND langid = 'dut' AND label = 'Favorieten lijst';
