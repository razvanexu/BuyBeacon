ALTER TABLE stores DROP CONSTRAINT stores_status_check;
ALTER TABLE stores DROP CONSTRAINT stores_rejection_check;
ALTER TABLE stores DROP CONSTRAINT stores_approved_shop_check;

ALTER TABLE stores RENAME COLUMN approved_shop_id TO active_shop_id;
ALTER TABLE stores RENAME COLUMN rejection_reason TO disabled_reason;
ALTER TABLE stores RENAME CONSTRAINT stores_approved_shop_key TO stores_active_shop_key;

UPDATE stores
SET status = 'REJECTED', disabled_reason = 'Magazinul de pe hartă e deja al altei firme.', version = version + 1
WHERE status = 'PENDING' AND EXISTS (
    SELECT 1 FROM stores holder
    JOIN companies holder_company ON holder_company.id = holder.company_id
    JOIN companies own_company ON own_company.id = stores.company_id
    WHERE holder.shop_id = stores.shop_id
      AND (holder.status = 'APPROVED'
        OR (holder.status = 'PENDING' AND holder_company.enabled AND NOT own_company.enabled)
        OR (holder.status = 'PENDING' AND holder_company.enabled = own_company.enabled AND holder.id < stores.id))
);

UPDATE shopping_list_items
SET target_shop_id = NULL, target_shop_name = NULL, target_shop_latitude = NULL, target_shop_longitude = NULL,
    target_store_id = NULL
WHERE target_shop_id IN (SELECT 'store:' || s.id FROM stores s WHERE s.status = 'REJECTED');

UPDATE shopping_list_items
SET target_shop_id = (SELECT COALESCE(s.shop_id, 'store:' || s.id) FROM stores s WHERE s.id = target_store_id),
    target_shop_name = (SELECT s.name FROM stores s WHERE s.id = target_store_id),
    target_shop_latitude = (SELECT s.latitude FROM stores s WHERE s.id = target_store_id),
    target_shop_longitude = (SELECT s.longitude FROM stores s WHERE s.id = target_store_id)
WHERE target_store_id IN (
    SELECT s.id FROM stores s JOIN companies c ON c.id = s.company_id WHERE s.status = 'PENDING' AND c.enabled
);

UPDATE stores SET status = 'DISABLED' WHERE status = 'REJECTED';
UPDATE stores SET status = 'ACTIVE', active_shop_id = shop_id WHERE status IN ('PENDING', 'APPROVED');

ALTER TABLE stores ADD CONSTRAINT stores_status_check CHECK (status IN ('ACTIVE', 'DISABLED'));
ALTER TABLE stores ADD CONSTRAINT stores_disabled_check CHECK (
    (status = 'DISABLED' AND disabled_reason IS NOT NULL)
    OR (status <> 'DISABLED' AND disabled_reason IS NULL)
);
ALTER TABLE stores ADD CONSTRAINT stores_active_shop_check CHECK (
    (status = 'ACTIVE' AND shop_id IS NOT NULL AND active_shop_id IS NOT NULL AND active_shop_id = shop_id)
    OR ((status <> 'ACTIVE' OR shop_id IS NULL) AND active_shop_id IS NULL)
);
