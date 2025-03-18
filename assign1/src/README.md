# Assign 1

O nosso código é constituído por 3 ficheiros, todas para o cálculo da multiplicação de matrizes. <br>
O ficheiro matrixproduct.cpp tem as funcionalidadades de  multiplicar matrizes de forma normal, por linha e por blocos.

### Compilar e Executar:
```
g++ -O2 matrixproduct.cpp -o matrixproduct -lpapi
./matrixproduct
```
O ficheiro matrixparalelo.cpp tem as funcionalidadades de  multiplicar matrizes por linha de forma paralela de duas formas diferentes.

### Compilar e Executar:
```
g++ -O2 matrixparalelo.cpp -o matrixparelo -lpapi -fopenmp
./matrixparalelo
```

O ficheiro matrixproduct.java tem as funcionalidadades de  multiplicar matrizes de forma normal e por linha.

Todos os ficheiros medem o tempo de execução para cada multiplicação executada, as implementações feitas em c++ utilizam o papi para medir o número de caches misses da L1 e L2.
