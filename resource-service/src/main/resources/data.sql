-- 仅为初始空表提供示例。默认演示环境的教育技术实验中心编号为 2。
INSERT INTO resource_category (id, name)
SELECT seed.id, seed.name FROM (
    SELECT 1 AS id, '影像设备' AS name UNION ALL SELECT 2, '教学场地'
) seed WHERE NOT EXISTS (SELECT 1 FROM resource_category);

INSERT INTO teaching_resource (id, name, type, category_id, org_id, enabled, total_stock, capacity, open_time, close_time)
SELECT seed.id, seed.name, seed.type, c.id, 2, seed.enabled, seed.stock, seed.capacity, seed.opens, seed.closes
FROM (
    SELECT 1 AS id, '微单相机' AS name, 'EQUIPMENT' AS type, '影像设备' AS category, TRUE AS enabled,
           8 AS stock, NULL AS capacity, NULL AS opens, NULL AS closes
    UNION ALL SELECT 2, '录播教室 A101', 'VENUE', '教学场地', TRUE, NULL, 40, '08:00:00', '21:00:00'
    UNION ALL SELECT 3, '高清摄像机', 'EQUIPMENT', '影像设备', FALSE, 3, NULL, NULL, NULL
) seed JOIN resource_category c ON c.name = seed.category
WHERE NOT EXISTS (SELECT 1 FROM teaching_resource);
