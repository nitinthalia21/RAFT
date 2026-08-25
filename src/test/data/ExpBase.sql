SELECT
"Counterparty"=RTRIM(P.prty,0,9),
"Address"=P.address,
"Address Details" = P.address_details
FROM
    party P
    Join counterparty C
WHERE
    1=1
AND
(
    (RTRIM(P.prty,0,9)='Barclays' AND P.address='100LS') OR
    (RTRIM(P.prty,0,9)='Barclays' AND P.address='200LS')
)

UNION

SELECT
"Counterparty"=C.BOOK,
"Address"=P.address,
"Address Details" = P.address_details
FROM party P
Join book C
WHERE 1=1
AND
(
    (C.BOOK='Barclays')
)
