UPDATE ontology_version v
JOIN ontology o ON o.id=v.ontology_id
   SET v.status='DEPRECATED',
       v.change_summary='已废弃：演示发布过程发现字符编码异常，内容由 1.1.1 修复替代'
 WHERE o.code='payment_finance'
   AND v.version_no='1.1.0'
   AND v.status='PUBLISHED';
