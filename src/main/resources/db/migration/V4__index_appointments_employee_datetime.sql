-- Acelera las consultas de disponibilidad y agenda, que filtran por empleado y
-- rango de fecha/hora (findByEmployeeAndAppointmentDatetimeBetween y la futura
-- agenda por día/semana). Solo añade un índice; no modifica tablas ni datos.

create index idx_appointments_employee_datetime
    on appointments (employee_id, appointment_datetime);
