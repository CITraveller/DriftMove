INSERT INTO users(name, role) VALUES ('Demo Customer','CUSTOMER'), ('Demo Partner','PARTNER');
INSERT INTO wallets(user_id,balance,locked_min)
 SELECT id, CASE WHEN role='PARTNER' THEN 850 ELSE 1200 END, CASE WHEN role='PARTNER' THEN 250 ELSE 0 END
 FROM users WHERE name IN ('Demo Customer','Demo Partner');
INSERT INTO partners(user_id,name,vehicle_type_id,vehicle_number,kyc_status,is_online)
 SELECT u.id,'Rohit Kulkarni',v.id,'MH12 AB 1234','APPROVED',true
 FROM users u CROSS JOIN vehicle_types v WHERE u.name='Demo Partner' AND v.name='8ft';
INSERT INTO partners(name,vehicle_type_id,vehicle_number,kyc_status)
 SELECT 'Amit Shah',id,'MH14 CD 5678','APPROVED' FROM vehicle_types WHERE name='3 Wheeler';
INSERT INTO partners(name,vehicle_type_id,vehicle_number,kyc_status)
 SELECT 'Vikram Deshmukh',id,'MH12 JK 7890','UNDER_REVIEW' FROM vehicle_types WHERE name='7ft';
INSERT INTO trips(customer_id,partner_id,vehicle_type_id,status,fare,distance_km)
 SELECT u.id,p.id,v.id,'IN_TRANSIT',670,15 FROM users u CROSS JOIN partners p CROSS JOIN vehicle_types v
 WHERE u.name='Demo Customer' AND p.name='Rohit Kulkarni' AND v.name='8ft';
INSERT INTO trip_stops(trip_id,sequence,address)
 SELECT id,0,'Wadgaon Sheri' FROM trips WHERE customer_id=(SELECT id FROM users WHERE name='Demo Customer' LIMIT 1);
INSERT INTO trip_stops(trip_id,sequence,address)
 SELECT id,1,'Kharadi' FROM trips WHERE customer_id=(SELECT id FROM users WHERE name='Demo Customer' LIMIT 1);
