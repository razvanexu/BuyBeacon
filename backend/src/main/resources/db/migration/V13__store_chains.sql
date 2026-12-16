CREATE TABLE store_chains (
    id VARCHAR(50) NOT NULL,
    name VARCHAR(100) NOT NULL,
    name_starts VARCHAR(500) NOT NULL,
    osm_tags VARCHAR(500) NOT NULL,
    CONSTRAINT store_chains_pkey PRIMARY KEY (id),
    CONSTRAINT store_chains_name_key UNIQUE (name),
    CONSTRAINT store_chains_values_check CHECK (name <> '' AND name_starts <> '' AND osm_tags <> '')
);

INSERT INTO store_chains (id, name, name_starts, osm_tags) VALUES
    ('lidl', 'Lidl', 'lidl', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('kaufland', 'Kaufland', 'kaufland', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('penny', 'Penny', 'penny', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('mega-image', 'Mega Image', 'mega image', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('shop-and-go', 'Shop&Go', 'shop go,shop and go,shopgo,shop n go,mega image shop go,mega image shop and go,mega shop go', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('profi', 'Profi', 'profi', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('carrefour', 'Carrefour', 'carrefour', 'shop=supermarket'),
    ('carrefour-market', 'Carrefour Market', 'carrefour market', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('carrefour-express', 'Carrefour Express', 'carrefour express', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('supeco', 'Supeco', 'supeco', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('auchan', 'Auchan', 'auchan', 'shop=supermarket'),
    ('my-auchan', 'MyAuchan', 'my auchan,myauchan', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('la-doi-pasi', 'La Doi Pași', 'la doi pasi,ladoipasi,ladoi pasi', 'shop=supermarket,shop=convenience,shop=grocery,shop=department_store'),
    ('froo', 'Froo', 'froo', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('annabella', 'Annabella', 'annabella,anabella', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('unicarm', 'Unicarm', 'unicarm', 'shop=supermarket,shop=convenience,shop=grocery,shop=butcher'),
    ('diana', 'Diana', 'diana,supermarket diana', 'shop=supermarket,shop=convenience,shop=grocery,shop=butcher'),
    ('oncos', 'Oncos', 'oncos', 'shop=supermarket,shop=convenience,shop=grocery,shop=butcher'),
    ('cris-tim', 'CrisTim', 'cris tim,cristim', 'shop=supermarket,shop=convenience,shop=grocery,shop=butcher,shop=deli'),
    ('issa', 'Issa', 'issa', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('supermercato', 'SuperMercato', 'supermercato,super mercato', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('kj-center', 'KJ Center', 'kj center', 'shop=supermarket,shop=convenience,shop=grocery'),
    ('selgros', 'Selgros', 'selgros', 'shop=wholesale,shop=supermarket'),
    ('metro', 'Metro', 'metro', 'shop=wholesale,shop=supermarket'),
    ('dedeman', 'Dedeman', 'dedeman', 'shop=doityourself,shop=hardware,shop=trade'),
    ('leroy-merlin', 'Leroy Merlin', 'leroy merlin', 'shop=doityourself,shop=hardware,shop=trade'),
    ('hornbach', 'Hornbach', 'hornbach', 'shop=doityourself,shop=hardware,shop=trade'),
    ('brico-depot', 'Brico Dépôt', 'brico depot', 'shop=doityourself,shop=hardware,shop=trade'),
    ('ikea', 'IKEA', 'ikea', 'shop=furniture'),
    ('jysk', 'JYSK', 'jysk', 'shop=furniture'),
    ('mobexpert', 'Mobexpert', 'mobexpert', 'shop=furniture'),
    ('tedi', 'TEDi', 'tedi', 'shop=variety_store,shop=department_store'),
    ('action', 'Action', 'action', 'shop=variety_store,shop=department_store,shop=supermarket'),
    ('pepco', 'Pepco', 'pepco', 'shop=clothes,shop=department_store,shop=variety_store,shop=interior_decoration,shop=supermarket'),
    ('kik', 'KiK', 'kik', 'shop=clothes,shop=department_store'),
    ('altex', 'Altex', 'altex', 'shop=electronics,shop=appliance'),
    ('media-galaxy', 'Media Galaxy', 'media galaxy', 'shop=electronics,shop=appliance'),
    ('flanco', 'Flanco', 'flanco', 'shop=electronics,shop=appliance'),
    ('dm', 'dm', 'dm', 'shop=chemist,shop=cosmetics,shop=perfumery'),
    ('douglas', 'Douglas', 'douglas', 'shop=chemist,shop=cosmetics,shop=perfumery'),
    ('sephora', 'Sephora', 'sephora', 'shop=chemist,shop=cosmetics,shop=perfumery'),
    ('marionnaud', 'Marionnaud', 'marionnaud', 'shop=chemist,shop=cosmetics,shop=perfumery'),
    ('animax', 'Animax', 'animax', 'shop=pet'),
    ('fressnapf', 'Fressnapf', 'fressnapf', 'shop=pet'),
    ('zoo-center', 'Zoo Center', 'zoo center,zoocenter', 'shop=pet'),
    ('decathlon', 'Decathlon', 'decathlon', 'shop=sports'),
    ('sportisimo', 'Sportisimo', 'sportisimo', 'shop=sports'),
    ('hervis', 'Hervis', 'hervis', 'shop=sports'),
    ('intersport', 'Intersport', 'intersport', 'shop=sports'),
    ('carturesti', 'Cărturești', 'carturesti,libraria carturesti,librariile carturesti', 'shop=books'),
    ('diverta', 'Diverta', 'diverta,libraria diverta', 'shop=books');

ALTER TABLE shopping_list_items ADD COLUMN target_chain_id VARCHAR(50);

ALTER TABLE shopping_list_items ADD CONSTRAINT shopping_list_items_target_chain_id_fkey
    FOREIGN KEY (target_chain_id) REFERENCES store_chains (id);

ALTER TABLE shopping_list_items ADD CONSTRAINT shopping_list_items_one_target_check
    CHECK (target_chain_id IS NULL OR target_shop_id IS NULL);
