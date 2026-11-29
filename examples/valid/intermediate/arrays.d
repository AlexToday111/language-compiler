var values := [10, 20]
values[5] := 50
values[2] := 25
var total := 0
for value in values loop
    print value
    total := total + value
end
print total
var joined := values + [60]
print joined[6]
