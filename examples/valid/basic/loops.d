var total := 0
for i in 1..4 loop
    total := total + i
end
print total
while total > 8 loop
    total := total - 1
end
loop
    print total
    exit
end
