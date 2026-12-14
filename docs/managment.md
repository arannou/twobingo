# Management

This project uses scrum agility method. Work is splited in user-stories. The team works in sprints of 1 month including ceremonies like
- planning & grooming
- daily stand-up meeting
- spring review
- sprint retrospective

## Definition of ready (DOR)

- US has a clear and short title
- US description respects format AS <who> I WANT <what> SO THAT <why>
- US is prioritized (high, medium, low) depending on how necessary the feature is and if other US depends on it
- US has functional and/or technical details to help guiding the developer
- If the US requires a Study or a POC, it should have been done prior and is linked
- US has no obstacles (dependencies on other US are resolved) and no questions remains (technical or functional)
- US as story points estimation respecting fibbonacci suit (1 2 3 5 8 13) where 13 is max, any task estimated above 13 must be splitted into two or more distinct US
- US has 1 to 4 acceptance criterias
- US is in status 'Ready' (in folder /ready)

## Definition of done (DOD)

- Newly produced code is reviewed and feedbacks are resolved
- Feature branch is merged into develop branch with no conflicts
- Existing tests all succeed (non-regression)
- New tests are added according to the test strategy
- acceptance criterias are met
- functional feature is working
- user and technical documentations are updated according documentation strategy

## Documentation strategy

Each feature needs to be documented in two ways
* for the end user = user manual
* for the developper = technical documentation
In addition, when resolving a bug, technical documentation can be updated
### User manual
The user manual [user-manual.md](product/user-manual.md) contains a small paragraph for key features like
```
To create an grid
Info: you need to be a connected user, to create an account see section <section>
1. Go to home page
2. Click on <label> button
3. Fill all required fields <field>
4. Click Save button
Result: the grid is created, you are redirected to <page>
```
### Technical documentation
This doc is under /technical folder. It contains precious info linking US files to code files, and explains how the feature is implemented, technical choices, challenges, tricks and anything relevant.
It says where to find which feature logic, some schemas if needed.
