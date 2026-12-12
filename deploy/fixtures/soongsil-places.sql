-- For a clean local test database. Kakao place IDs in row order:
-- 20634995, 1911496775, 394633220, 10115594. Hours, menus and offers below are test scenarios.
SET NAMES utf8mb4;
START TRANSACTION;
INSERT INTO store (id,name,category,address,location,description,open_time,close_time,recommended,created_at,updated_at) VALUES
(101, '불타는소금구이 상도동점', 'KOREAN', '서울 동작구 상도로58길 2', ST_GeomFromText('POINT(126.953233131905 37.4960324103746)',4326,'axis-order=long-lat'), '테스트 데이터', '00:00', '23:59', 0, NOW(), NOW()),
(102, '자월당', 'WESTERN', '서울 동작구 상도로62길 37', ST_GeomFromText('POINT(126.953313509321 37.49589098411265)',4326,'axis-order=long-lat'), '테스트 데이터', '00:00', '23:59', 0, NOW(), NOW()),
(103, '바다해물칼국수', 'KOREAN', '서울 동작구 상도로62길 45', ST_GeomFromText('POINT(126.953024939566 37.4962215391683)',4326,'axis-order=long-lat'), '테스트 데이터', '00:00', '23:59', 0, NOW(), NOW()),
(104, '가야성', 'CHINESE', '서울 동작구 상도로62길 33', ST_GeomFromText('POINT(126.953473088254 37.495679310503)',4326,'axis-order=long-lat'), '테스트 데이터', '00:00', '23:59', 0, NOW(), NOW());
INSERT INTO benefit (id,store_id,title,content,period_text,published,partner,published_at,created_at,updated_at) VALUES
(1,101,'[테스트] 점심 10% 할인','테스트','테스트 기간',1,0,NOW(),NOW(),NOW()),
(3,102,'[테스트] 학생 제휴 할인','테스트','테스트 기간',1,1,NOW(),NOW(),NOW());
INSERT INTO menu (id,store_id,name,price,signature,sold_out,created_at,updated_at) VALUES
(103,103,'[테스트] 칼국수',8000,1,0,NOW(),NOW());
INSERT INTO closing_deal (id,store_id,menu_id,original_price,sale_price,stock,open_at,pickup_end_at,status,version,created_at,updated_at) VALUES
(2,103,103,8000,5000,3,NOW()-INTERVAL 1 HOUR,NOW()+INTERVAL 4 HOUR,'OPEN',0,NOW(),NOW());
COMMIT;