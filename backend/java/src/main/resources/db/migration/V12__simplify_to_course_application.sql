-- Course application: candidates and administrators only, rule-based scoring only.
-- Removes the recruiter, research, human-review and machine-learning parts and adds preset jobs.

-- Roles and permissions.
DELETE rp FROM sim_role_permission rp JOIN sim_role r ON r.id = rp.role_id WHERE r.role_code IN ('HR', 'RESEARCHER');
DELETE ur FROM sim_user_role ur JOIN sim_role r ON r.id = ur.role_id WHERE r.role_code IN ('HR', 'RESEARCHER');
DELETE FROM sim_role WHERE role_code IN ('HR', 'RESEARCHER');
DELETE rp FROM sim_role_permission rp JOIN sim_permission p ON p.id = rp.permission_id
WHERE p.permission_code LIKE 'simrecrut:hr-case:%' OR p.permission_code LIKE 'simrecrut:review:%'
   OR p.permission_code LIKE 'simrecrut:research:%';
DELETE FROM sim_permission
WHERE permission_code LIKE 'simrecrut:hr-case:%' OR permission_code LIKE 'simrecrut:review:%'
   OR permission_code LIKE 'simrecrut:research:%';
UPDATE sim_permission SET name = 'Edit managed drafts', description = 'Edit managed drafts'
WHERE permission_code = 'simrecrut:job:edit';
UPDATE sim_permission SET description = 'Confirm reviewed facts and delete the original PDF.'
WHERE permission_code = 'simrecrut:resume:confirm';
INSERT INTO sim_role_permission (role_id, permission_id)
SELECT r.id, p.id FROM sim_role r JOIN sim_permission p ON p.permission_code IN
    ('simrecrut:job:list', 'simrecrut:job:create', 'simrecrut:job:edit', 'simrecrut:job:publish')
WHERE r.role_code = 'ADMIN' AND NOT EXISTS
    (SELECT 1 FROM sim_role_permission x WHERE x.role_id = r.id AND x.permission_id = p.id);
DELETE FROM sim_user WHERE username = 'local_model_import' AND status = 'DISABLED';

-- Tables that no remaining feature uses.
DROP TABLE IF EXISTS
    sim_experiment_metric, sim_experiment_result, sim_experiment_subject_assessment, sim_experiment_variant,
    sim_experiment_subject, sim_experiment, sim_human_review, sim_ml_result, sim_case_access_grant,
    sim_case_research_attribute, sim_case_model_input, sim_model_version, sim_training_run, sim_training_case,
    sim_training_experiment, sim_corpus_job_member, sim_corpus_profile_member, sim_corpus_version,
    sim_research_profile_attribute, sim_research_profile, sim_dataset_source, sim_idempotency_record;

-- Cases are scored by the matching rule alone.
ALTER TABLE sim_assessment_case
    DROP CHECK ck_sim_case_human_status,
    DROP COLUMN human_status,
    DROP COLUMN neutral_model_version_id,
    DROP COLUMN biased_model_version_id;
ALTER TABLE sim_protocol_version
    DROP COLUMN feature_schema_version_id,
    DROP COLUMN bias_protocol_version_id;
DROP TABLE IF EXISTS sim_feature_schema_version, sim_bias_protocol_version;

-- Every administrator manages every job; a preset job has no author.
ALTER TABLE sim_job
    DROP CHECK ck_sim_job_source_type,
    DROP COLUMN source_type,
    DROP COLUMN source_dataset_id,
    DROP COLUMN source_record_id,
    DROP COLUMN owner_user_id;
ALTER TABLE sim_job_version
    DROP CHECK ck_sim_job_extraction_status,
    DROP COLUMN extraction_status,
    DROP COLUMN extraction_token,
    DROP COLUMN extraction_error,
    DROP COLUMN extraction_started_at,
    MODIFY COLUMN created_by BIGINT NULL;

-- The frozen rule file is model_artifacts/rules/objective-curated-v8-online-v1.json.
INSERT INTO sim_matching_rule_version (version_code, config_path, config_sha256, description, status, frozen_at)
SELECT 'objective-curated-v8-online-v1', 'objective-curated-v8-online-v1.json',
    '60844993be6f8eb45824f60052b8bfc8d659a4371d436c705a4d8f7307166b7d', 'Rule-based matching.', 'FROZEN', UTC_TIMESTAMP(3)
WHERE NOT EXISTS (SELECT 1 FROM sim_matching_rule_version WHERE version_code = 'objective-curated-v8-online-v1');
INSERT INTO sim_protocol_version (matching_rule_version_id, version_code, t_rule, status)
SELECT id, 'rules-only-v1', 0.7, 'FROZEN' FROM sim_matching_rule_version
WHERE version_code = 'objective-curated-v8-online-v1';

-- Preset jobs.
INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB001', 'Java Backend Developer', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV001', 1, 1, j.title, 'Paris, France',
    'Build and maintain REST services for an online learning platform. You will write Java and Spring Boot code, design SQL tables, review pull requests and keep the services documented. The team works in English and expects a computing degree and two years of software experience.',
    '["SKILLS", "EXPERIENCE", "EDUCATION", "LANGUAGES", "PROJECTS"]',
    '[{"criterionType": "SKILLS", "requirementCode": "BACKEND_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["JAVA", "SPRING_BOOT", "SQL", "GIT"]}}, {"criterionType": "EXPERIENCE", "requirementCode": "BACKEND_EXPERIENCE", "mandatory": false, "payload": {"targetYears": 2, "relevantRoleFamilyCodes": ["BACKEND_DEVELOPER", "SOFTWARE_ENGINEERING"]}}, {"criterionType": "EDUCATION", "requirementCode": "COMPUTING_DEGREE", "mandatory": false, "payload": {"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING"]}}, {"criterionType": "LANGUAGES", "requirementCode": "ENGLISH_B2", "mandatory": false, "payload": {"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B2"}]}}, {"criterionType": "PROJECTS", "requirementCode": "API_PROJECT", "mandatory": false, "payload": {"assessedConditionCodes": ["API_DEVELOPMENT"]}}]',
    0.4, 0.25, 0.15, 0.1, 0.1, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB001';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'BACKEND_SKILLS', CAST('{"assessedSkillCodes": ["JAVA", "SPRING_BOOT", "SQL", "GIT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV001'
UNION ALL SELECT id, 'EXPERIENCE', 'BACKEND_EXPERIENCE', CAST('{"targetYears": 2, "relevantRoleFamilyCodes": ["BACKEND_DEVELOPER", "SOFTWARE_ENGINEERING"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV001'
UNION ALL SELECT id, 'EDUCATION', 'COMPUTING_DEGREE', CAST('{"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV001'
UNION ALL SELECT id, 'LANGUAGES', 'ENGLISH_B2', CAST('{"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B2"}]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV001'
UNION ALL SELECT id, 'PROJECTS', 'API_PROJECT', CAST('{"assessedConditionCodes": ["API_DEVELOPMENT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 4
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV001';

INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB002', 'Frontend Developer', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV002', 1, 1, j.title, 'Lyon, France',
    'Create accessible pages for a booking website with Vue and TypeScript. You will turn designs into components, fix browser defects and write component tests. One year of software experience and a finished web project are expected.',
    '["SKILLS", "EXPERIENCE", "LANGUAGES", "PROJECTS"]',
    '[{"criterionType": "SKILLS", "requirementCode": "FRONTEND_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["JAVASCRIPT", "TYPESCRIPT", "VUE", "HTML", "CSS"]}}, {"criterionType": "EXPERIENCE", "requirementCode": "FRONTEND_EXPERIENCE", "mandatory": false, "payload": {"targetYears": 1, "relevantRoleFamilyCodes": ["SOFTWARE_ENGINEERING"]}}, {"criterionType": "LANGUAGES", "requirementCode": "ENGLISH_B1", "mandatory": false, "payload": {"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B1"}]}}, {"criterionType": "PROJECTS", "requirementCode": "WEB_PROJECT", "mandatory": false, "payload": {"assessedConditionCodes": ["WEB_APPLICATION"]}}]',
    0.5, 0.2, 0, 0.1, 0.2, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB002';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'FRONTEND_SKILLS', CAST('{"assessedSkillCodes": ["JAVASCRIPT", "TYPESCRIPT", "VUE", "HTML", "CSS"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV002'
UNION ALL SELECT id, 'EXPERIENCE', 'FRONTEND_EXPERIENCE', CAST('{"targetYears": 1, "relevantRoleFamilyCodes": ["SOFTWARE_ENGINEERING"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV002'
UNION ALL SELECT id, 'LANGUAGES', 'ENGLISH_B1', CAST('{"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B1"}]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV002'
UNION ALL SELECT id, 'PROJECTS', 'WEB_PROJECT', CAST('{"assessedConditionCodes": ["WEB_APPLICATION"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV002';

INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB003', 'Software Test Engineer', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV003', 1, 1, j.title, 'Remote, France',
    'Plan and automate tests for a payment service. You will write test cases, automate them in Java or Python and report defects clearly. At least one year of testing or software experience is required, and French is used with customers.',
    '["SKILLS", "EXPERIENCE", "EDUCATION", "LANGUAGES"]',
    '[{"criterionType": "SKILLS", "requirementCode": "TEST_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["JAVA", "PYTHON", "SQL", "GIT"]}}, {"criterionType": "EXPERIENCE", "requirementCode": "TEST_EXPERIENCE", "mandatory": true, "payload": {"targetYears": 2, "relevantRoleFamilyCodes": ["SOFTWARE_TESTING", "SOFTWARE_ENGINEERING"], "minimumYears": 1}}, {"criterionType": "EDUCATION", "requirementCode": "COMPUTING_DEGREE", "mandatory": false, "payload": {"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING"]}}, {"criterionType": "LANGUAGES", "requirementCode": "FRENCH_AND_ENGLISH", "mandatory": false, "payload": {"requiredLanguages": [{"languageCode": "FR", "minimumLevelCode": "B2"}, {"languageCode": "EN", "minimumLevelCode": "B1"}]}}]',
    0.4, 0.3, 0.1, 0.2, 0, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB003';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'TEST_SKILLS', CAST('{"assessedSkillCodes": ["JAVA", "PYTHON", "SQL", "GIT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV003'
UNION ALL SELECT id, 'EXPERIENCE', 'TEST_EXPERIENCE', CAST('{"targetYears": 2, "relevantRoleFamilyCodes": ["SOFTWARE_TESTING", "SOFTWARE_ENGINEERING"], "minimumYears": 1}' AS JSON), 1, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV003'
UNION ALL SELECT id, 'EDUCATION', 'COMPUTING_DEGREE', CAST('{"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV003'
UNION ALL SELECT id, 'LANGUAGES', 'FRENCH_AND_ENGLISH', CAST('{"requiredLanguages": [{"languageCode": "FR", "minimumLevelCode": "B2"}, {"languageCode": "EN", "minimumLevelCode": "B1"}]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV003';

INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB004', 'Data Analyst', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV004', 1, 1, j.title, 'Lille, France',
    'Analyse sales data and explain the results to shop managers. You will write SQL queries, clean data with Python and prepare monthly reports. A bachelor degree in mathematics, computing or business is required.',
    '["SKILLS", "EXPERIENCE", "EDUCATION", "LANGUAGES"]',
    '[{"criterionType": "SKILLS", "requirementCode": "DATA_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["PYTHON", "SQL"]}}, {"criterionType": "EXPERIENCE", "requirementCode": "ANALYSIS_EXPERIENCE", "mandatory": false, "payload": {"targetYears": 2, "relevantRoleFamilyCodes": ["DATA_ANALYSIS"]}}, {"criterionType": "EDUCATION", "requirementCode": "QUANTITATIVE_DEGREE", "mandatory": true, "payload": {"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["MATHEMATICS", "COMPUTER_SCIENCE", "BUSINESS"]}}, {"criterionType": "LANGUAGES", "requirementCode": "FRENCH_C1", "mandatory": false, "payload": {"requiredLanguages": [{"languageCode": "FR", "minimumLevelCode": "C1"}]}}]',
    0.4, 0.2, 0.25, 0.15, 0, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB004';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'DATA_SKILLS', CAST('{"assessedSkillCodes": ["PYTHON", "SQL"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV004'
UNION ALL SELECT id, 'EXPERIENCE', 'ANALYSIS_EXPERIENCE', CAST('{"targetYears": 2, "relevantRoleFamilyCodes": ["DATA_ANALYSIS"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV004'
UNION ALL SELECT id, 'EDUCATION', 'QUANTITATIVE_DEGREE', CAST('{"minimumDegreeLevelCode": "BACHELOR", "acceptedSubjectCodes": ["MATHEMATICS", "COMPUTER_SCIENCE", "BUSINESS"]}' AS JSON), 1, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV004'
UNION ALL SELECT id, 'LANGUAGES', 'FRENCH_C1', CAST('{"requiredLanguages": [{"languageCode": "FR", "minimumLevelCode": "C1"}]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV004';

INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB005', 'DevOps Engineer', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV005', 1, 1, j.title, 'Toulouse, France',
    'Run the build and deployment tools of a software company. You will maintain Linux servers, package services with Docker and improve automated deployments. Linux and Docker are both required.',
    '["SKILLS", "EXPERIENCE", "PROJECTS"]',
    '[{"criterionType": "SKILLS", "requirementCode": "REQUIRED_PLATFORM_SKILLS", "mandatory": true, "payload": {"assessedSkillCodes": ["LINUX", "DOCKER"]}}, {"criterionType": "SKILLS", "requirementCode": "OTHER_PLATFORM_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["GIT", "PYTHON"]}}, {"criterionType": "EXPERIENCE", "requirementCode": "PLATFORM_EXPERIENCE", "mandatory": false, "payload": {"targetYears": 3, "relevantRoleFamilyCodes": ["SOFTWARE_ENGINEERING", "BACKEND_DEVELOPER"]}}, {"criterionType": "PROJECTS", "requirementCode": "DEPLOYMENT_PROJECT", "mandatory": false, "payload": {"assessedConditionCodes": ["DEPLOYMENT"]}}]',
    0.6, 0.3, 0, 0, 0.1, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB005';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'REQUIRED_PLATFORM_SKILLS', CAST('{"assessedSkillCodes": ["LINUX", "DOCKER"]}' AS JSON), 1, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV005'
UNION ALL SELECT id, 'SKILLS', 'OTHER_PLATFORM_SKILLS', CAST('{"assessedSkillCodes": ["GIT", "PYTHON"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV005'
UNION ALL SELECT id, 'EXPERIENCE', 'PLATFORM_EXPERIENCE', CAST('{"targetYears": 3, "relevantRoleFamilyCodes": ["SOFTWARE_ENGINEERING", "BACKEND_DEVELOPER"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV005'
UNION ALL SELECT id, 'PROJECTS', 'DEPLOYMENT_PROJECT', CAST('{"assessedConditionCodes": ["DEPLOYMENT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV005';

INSERT INTO sim_job (public_id, title, status) VALUES ('01JF00000000000000000JB006', 'Junior Software Engineer (Graduate)', 'ACTIVE');
INSERT INTO sim_job_version (job_id, matching_rule_version_id, public_id, version_no, revision_no, title_snapshot,
    work_location, description, active_criteria_json, public_requirements_json,
    weight_skills, weight_experience, weight_education, weight_languages, weight_projects, status, published_at)
SELECT j.id, r.id, '01JF00000000000000000JV006', 1, 1, j.title, 'Issy-les-Moulineaux, France',
    'Join a product team after your studies. You will learn the codebase with a mentor, fix small defects and deliver features in Java and JavaScript. No professional experience is needed, but a master degree and one software project are expected.',
    '["SKILLS", "EDUCATION", "LANGUAGES", "PROJECTS"]',
    '[{"criterionType": "SKILLS", "requirementCode": "GRADUATE_SKILLS", "mandatory": false, "payload": {"assessedSkillCodes": ["JAVA", "JAVASCRIPT", "SQL", "GIT"]}}, {"criterionType": "EDUCATION", "requirementCode": "MASTER_DEGREE", "mandatory": false, "payload": {"minimumDegreeLevelCode": "MASTER", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING", "MATHEMATICS"]}}, {"criterionType": "LANGUAGES", "requirementCode": "ENGLISH_B2", "mandatory": false, "payload": {"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B2"}]}}, {"criterionType": "PROJECTS", "requirementCode": "STUDENT_PROJECT", "mandatory": false, "payload": {"assessedConditionCodes": ["API_DEVELOPMENT"]}}]',
    0.35, 0, 0.35, 0.15, 0.15, 'PUBLISHED', UTC_TIMESTAMP(3)
FROM sim_job j JOIN sim_matching_rule_version r ON r.version_code = 'objective-curated-v8-online-v1'
WHERE j.public_id = '01JF00000000000000000JB006';
INSERT INTO sim_job_requirement (job_version_id, criterion_type, requirement_code, payload_json, mandatory,
    public_visible, assessment_included, reviewed, warnings_json, display_order)
SELECT id, 'SKILLS', 'GRADUATE_SKILLS', CAST('{"assessedSkillCodes": ["JAVA", "JAVASCRIPT", "SQL", "GIT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 0
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV006'
UNION ALL SELECT id, 'EDUCATION', 'MASTER_DEGREE', CAST('{"minimumDegreeLevelCode": "MASTER", "acceptedSubjectCodes": ["COMPUTER_SCIENCE", "ENGINEERING", "MATHEMATICS"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 1
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV006'
UNION ALL SELECT id, 'LANGUAGES', 'ENGLISH_B2', CAST('{"requiredLanguages": [{"languageCode": "EN", "minimumLevelCode": "B2"}]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 2
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV006'
UNION ALL SELECT id, 'PROJECTS', 'STUDENT_PROJECT', CAST('{"assessedConditionCodes": ["API_DEVELOPMENT"]}' AS JSON), 0, 1, 1, 1, CAST('[]' AS JSON), 3
    FROM sim_job_version WHERE public_id = '01JF00000000000000000JV006';
