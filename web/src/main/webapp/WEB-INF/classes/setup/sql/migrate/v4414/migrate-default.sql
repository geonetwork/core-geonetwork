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

-- Translate the favorite records selection label. Only update labels that still have the English text set in 4.4.13.
UPDATE SelectionsDes SET label = 'السجلات المفضلة' WHERE iddes = 0 AND langid = 'ara' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Ընտրյալ գրառումներ' WHERE iddes = 0 AND langid = 'arm' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Seçilmiş qeydlər' WHERE iddes = 0 AND langid = 'aze' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = '收藏的记录' WHERE iddes = 0 AND langid = 'chi' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Suosikkitietueet' WHERE iddes = 0 AND langid = 'fin' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'რჩეული ჩანაწერები' WHERE iddes = 0 AND langid = 'geo' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Record preferiti' WHERE iddes = 0 AND langid = 'ita' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Favorittposter' WHERE iddes = 0 AND langid = 'nor' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Ulubione rekordy' WHERE iddes = 0 AND langid = 'pol' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Înregistrări favorite' WHERE iddes = 0 AND langid = 'rum' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Избранные записи' WHERE iddes = 0 AND langid = 'rus' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Obľúbené záznamy' WHERE iddes = 0 AND langid = 'slo' AND label = 'Favorite records [SK]';
UPDATE SelectionsDes SET label = 'Favori kayıtlar' WHERE iddes = 0 AND langid = 'tur' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Обрані записи' WHERE iddes = 0 AND langid = 'ukr' AND label = 'Favorite records';
UPDATE SelectionsDes SET label = 'Bản ghi yêu thích' WHERE iddes = 0 AND langid = 'vie' AND label = 'Favorite records';

UPDATE Settings SET value='4.4.14' WHERE name='system/platform/version';
UPDATE Settings SET value='SNAPSHOT' WHERE name='system/platform/subVersion';
