ALTER TABLE spg_page ADD COLUMN IF NOT EXISTS target varchar(255);
ALTER TABLE spg_page ADD COLUMN IF NOT EXISTS windowWidth integer;
ALTER TABLE spg_page ADD COLUMN IF NOT EXISTS windowHeight integer;

-- Translate the watch list selection label. Only update labels that still have the original English text.
UPDATE SelectionsDes SET label = 'قائمة المراقبة' WHERE iddes = 1 AND langid = 'ara' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Հսկացանկ' WHERE iddes = 1 AND langid = 'arm' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'İzləmə siyahısı' WHERE iddes = 1 AND langid = 'aze' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Llista de seguiment' WHERE iddes = 1 AND langid = 'cat' AND label = 'Watch list';
UPDATE SelectionsDes SET label = '监视列表' WHERE iddes = 1 AND langid = 'chi' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Volglijst' WHERE iddes = 1 AND langid = 'dut' AND label = 'Favorieten lijst';
UPDATE SelectionsDes SET label = 'Seurantalista' WHERE iddes = 1 AND langid = 'fin' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'კონტროლის სია' WHERE iddes = 1 AND langid = 'geo' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Beobachtungsliste' WHERE iddes = 1 AND langid = 'ger' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Record seguiti' WHERE iddes = 1 AND langid = 'ita' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Overvåkningsliste' WHERE iddes = 1 AND langid = 'nor' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Lista obserwowanych' WHERE iddes = 1 AND langid = 'pol' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Lista de observação' WHERE iddes = 1 AND langid = 'por' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Listă de urmărire' WHERE iddes = 1 AND langid = 'rum' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Список наблюдения' WHERE iddes = 1 AND langid = 'rus' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Zoznam sledovaných' WHERE iddes = 1 AND langid = 'slo' AND label = 'Watch list [SK]';
UPDATE SelectionsDes SET label = 'Lista de seguimiento' WHERE iddes = 1 AND langid = 'spa' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'İzleme listesi' WHERE iddes = 1 AND langid = 'tur' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Список спостереження' WHERE iddes = 1 AND langid = 'ukr' AND label = 'Watch list';
UPDATE SelectionsDes SET label = 'Danh sách theo dõi' WHERE iddes = 1 AND langid = 'vie' AND label = 'Watch list';

UPDATE Settings SET value='4.4.14' WHERE name='system/platform/version';
UPDATE Settings SET value='SNAPSHOT' WHERE name='system/platform/subVersion';
