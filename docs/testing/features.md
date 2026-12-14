# Features and rules

These rules describe the current behavior. Use them as the expected results of test cases.

| ID | Feature | Main rules |
| --- | --- | --- |
| F1 | Registration | The email needs a 6-digit code. A code is valid for 10 minutes and 5 attempts; a new one can be requested after 60 seconds. The password has 12 to 128 characters. Username and email are unique. Only candidate accounts can be created. |
| F2 | Sign-in and sign-out | Sign-in accepts the username or the email. 5 wrong passwords lock the sign-in for 15 minutes. A session lasts 30 minutes and ends at sign-out. A disabled account cannot sign in. |
| F3 | Password recovery | The answer is the same for a known and an unknown email. The code sets a new password and ends the existing sessions. |
| F4 | CV upload and extraction | One PDF of at most 10 MB. Text is read locally, with OCR for scanned pages. Skills, experience, education, languages and projects are extracted with their evidence. |
| F5 | CV review | The candidate can edit, add and remove facts. An empty section must be confirmed as empty. A confirmed CV is locked. The original PDF is removed after confirmation. |
| F6 | Job search | Only published versions are visible. Keyword, location and sorting can be combined. |
| F7 | Matching score | Score = sum of category match x weight, from 0 to 100. Accept needs at least 70 and every mandatory requirement. Strengths and gaps never mention a hidden requirement. |
| F8 | Job administration | Only an administrator can manage jobs. Weights total exactly 100%. Publication needs reviewed requirements. A published version never changes; editing creates a new draft. |
| F9 | Interface language | English, French and Chinese. Pages, API errors and emails follow the selected language. |

## Access rules

| Visitor | Can open |
| --- | --- |
| Not signed in | Published jobs, sign-in, registration and password recovery |
| Candidate | Own CVs, own simulations and published jobs |
| Administrator | Job administration, user accounts and roles |

A candidate receives 403 from administration routes. Another candidate's CV or simulation is
reported as not found.

## Candidates for test-driven development

These features do not exist yet. Write the failing test first.

- Favorite jobs
- Change the password while signed in
- Show the missing skills of a result
