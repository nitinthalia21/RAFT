SELECT
    "Counterparty"=RTRIM(P.prty,0,9),
    "Address"=P.address,
    "Operation"=CASE WHEN P.oper = 1 THEN 'BUY' ELSE 'SELL' END
    "Address Details" = P.address_details,
    "Post Code"=post_code,
    "BIC_Code"=C.bic_code
FROM
    party P
    Join counterparty C
WHERE
    1=1
--FILTER_CRITERIA--
{
Counterparty = RTRIM(P.prty,0,9)
Address = P.address
}

UNION

SELECT
    "Counterparty"=C.BOOK,
    "Address"=P.address,
    "Operation"=CASE WHEN P.oper = 1 THEN 'BUY' ELSE 'SELL' END
    "Address Details" = P.address_details,
    "Post Code"=post_code,
    "BIC_Code"=C.bic_code
FROM party P
Join book C
WHERE 1=1
--FILTER_CRITERIA--
  {
    Counterparty = C.BOOK
  }
