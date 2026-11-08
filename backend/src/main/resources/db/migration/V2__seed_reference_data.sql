-- Reference data for the demo domain (climate equipment service). Data, not code: change it freely.

INSERT INTO skill (code, name) VALUES
    ('HVAC_BASIC',          'Air conditioning: basic service'),
    ('HVAC_ADVANCED',       'Air conditioning: installation and diagnostics'),
    ('REFRIGERANT',         'Refrigerant handling (certified)'),
    ('ELECTRICAL',          'Electrical work'),
    ('VENTILATION',         'Ventilation systems'),
    ('HEATING',             'Heating and boilers');

INSERT INTO service_type (code, name, description, default_duration_min, base_priority, sla_hours) VALUES
    ('AC_INSPECTION',  'Air conditioner inspection',   'Seasonal check and filter cleaning',         60, 2,  72),
    ('AC_REPAIR',      'Air conditioner repair',       'Diagnostics and repair of a faulty unit',   120, 4,  24),
    ('AC_INSTALL',     'Air conditioner installation', 'Indoor and outdoor unit installation',      240, 3, 120),
    ('VENT_CLEANING',  'Ventilation cleaning',         'Cleaning of ducts and filters',              90, 2,  96),
    ('BOILER_SERVICE', 'Boiler service',               'Annual boiler inspection and maintenance',   90, 3,  48);

INSERT INTO service_type_skill (service_type_id, skill_id)
SELECT st.id, sk.id FROM service_type st JOIN skill sk ON
    (st.code = 'AC_INSPECTION'  AND sk.code = 'HVAC_BASIC') OR
    (st.code = 'AC_REPAIR'      AND sk.code IN ('HVAC_BASIC', 'REFRIGERANT')) OR
    (st.code = 'AC_INSTALL'     AND sk.code IN ('HVAC_ADVANCED', 'ELECTRICAL')) OR
    (st.code = 'VENT_CLEANING'  AND sk.code = 'VENTILATION') OR
    (st.code = 'BOILER_SERVICE' AND sk.code = 'HEATING');

INSERT INTO spare_part (sku, name, stock_qty, min_stock) VALUES
    ('FLT-AC-01',  'AC filter, standard',        40, 10),
    ('CAP-35UF',   'Run capacitor 35 uF',        25,  5),
    ('FAN-MTR-02', 'Outdoor fan motor',          10,  3),
    ('REF-R32-1',  'Refrigerant R32, 1 kg',      30,  8),
    ('THERM-01',   'Boiler thermostat',          12,  4);

-- Parameters of the scheduling model (section 2.5 of the thesis). Editable by the administrator.
INSERT INTO system_setting (key, value, description) VALUES
    ('planning.alpha',               '1.0',   'Weight of total travel time in the objective function'),
    ('planning.beta',                '0.5',   'Weight of workload imbalance between technicians'),
    ('planning.gamma',               '1000',  'Penalty for an unassigned request (multiplied by its priority weight)'),
    ('planning.avg_speed_kmh',       '40',    'Average travel speed used to estimate travel time'),
    ('planning.road_factor',         '1.3',   'Multiplier turning straight-line distance into road distance'),
    ('planning.horizon_days',        '2',     'How many days ahead the planner looks'),
    ('planning.solver_time_limit_s', '10',    'Time limit of the OR-Tools optimization stage'),
    ('booking.slot_minutes',         '30',    'Granularity of time slots offered to customers');
